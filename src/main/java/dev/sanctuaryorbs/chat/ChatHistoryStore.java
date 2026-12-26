package dev.sanctuaryorbs.chat;

import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;

/** Local-only permanent chat archive. All calls belong to the history worker, never rendering. */
public final class ChatHistoryStore implements AutoCloseable {
    public record Message(
            long id,
            long time,
            int offset,
            String session,
            String account,
            String server,
            String source,
            String text,
            String styles,
            boolean estimated,
            boolean favorite) {}

    public record Filter(
            String text,
            Long from,
            Long until,
            String account,
            String server,
            String source,
            boolean favorites) {
        public static Filter all() {
            return new Filter("", null, null, "", "", "", false);
        }
    }

    private final Connection connection;
    private final PreparedStatement insert;
    private volatile PreparedStatement activeQuery;

    public ChatHistoryStore(Path path) throws Exception {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Class.forName("org.sqlite.JDBC");
        connection = DriverManager.getConnection("jdbc:sqlite:" + path.toAbsolutePath());
        try (var s = connection.createStatement()) {
            s.execute("PRAGMA journal_mode=WAL");
            s.execute("PRAGMA busy_timeout=5000");
            s.execute(
                    "CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY,time INTEGER NOT"
                        + " NULL,offset INTEGER NOT NULL,session TEXT NOT NULL,run TEXT NOT NULL"
                        + " DEFAULT '',account TEXT NOT NULL,server TEXT NOT NULL,source TEXT NOT"
                        + " NULL,text TEXT NOT NULL,styles TEXT NOT NULL,estimated INTEGER NOT NULL"
                        + " DEFAULT 0,favorite INTEGER NOT NULL DEFAULT 0,import_key TEXT UNIQUE)");
            boolean hasRun = false;
            try (var columns = s.executeQuery("PRAGMA table_info(messages)")) {
                while (columns.next()) hasRun |= columns.getString("name").equals("run");
            }
            if (!hasRun) s.execute("ALTER TABLE messages ADD COLUMN run TEXT NOT NULL DEFAULT ''");
            s.execute("CREATE INDEX IF NOT EXISTS messages_time ON messages(time,id)");
            s.execute("CREATE INDEX IF NOT EXISTS messages_session ON messages(session,id)");
            s.execute("CREATE INDEX IF NOT EXISTS messages_run_time ON messages(run,time)");
            s.execute(
                    "CREATE INDEX IF NOT EXISTS messages_source_time ON messages(source,time,id)");
            s.execute(
                    "CREATE INDEX IF NOT EXISTS messages_account_time ON"
                        + " messages(account,time,id)");
            s.execute(
                    "CREATE INDEX IF NOT EXISTS messages_server_time ON messages(server,time,id)");
            s.execute(
                    "CREATE INDEX IF NOT EXISTS messages_favorite_time ON"
                        + " messages(favorite,time,id)");
            s.execute(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS search USING"
                        + " fts5(text,content='messages',content_rowid='id',tokenize='trigram')");
            s.execute(
                    "CREATE TRIGGER IF NOT EXISTS messages_ai AFTER INSERT ON messages BEGIN INSERT"
                        + " INTO search(rowid,text) VALUES(new.id,new.text); END");
            s.execute(
                    "CREATE TRIGGER IF NOT EXISTS messages_ad AFTER DELETE ON messages BEGIN INSERT"
                        + " INTO search(search,rowid,text) VALUES('delete',old.id,old.text); END");
            s.execute(
                    "CREATE TABLE IF NOT EXISTS files(path TEXT PRIMARY KEY,size INTEGER NOT"
                        + " NULL,mtime INTEGER NOT NULL)");
            s.execute(
                    "CREATE TABLE IF NOT EXISTS metadata(key TEXT PRIMARY KEY,value TEXT NOT"
                        + " NULL)");
            s.execute(
                    "CREATE TABLE IF NOT EXISTS recording(session TEXT NOT NULL,time INTEGER NOT"
                        + " NULL,paused INTEGER NOT NULL,PRIMARY KEY(session,time))");
            s.execute(
                    "CREATE TABLE IF NOT EXISTS pause_starts(session TEXT NOT NULL,time INTEGER NOT"
                        + " NULL,PRIMARY KEY(session,time))");
            repairGarbledImports(s);
            unstarRngMeterProgress(s);
        }
        insert =
                connection.prepareStatement(
                        "INSERT OR IGNORE INTO"
                            + " messages(time,offset,session,account,server,source,text,styles,estimated,import_key,run,favorite)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?)");
    }

    private static void repairGarbledImports(Statement s) throws SQLException {
        try (var r =
                s.executeQuery("SELECT value FROM metadata WHERE key='import_charset_repair_v1'")) {
            if (r.next()) return;
        }
        boolean hasGarbled;
        try (var r =
                s.executeQuery(
                        "SELECT 1 FROM messages WHERE source='IMPORTED' AND"
                            + " instr(text,char(65533))>0 LIMIT 1")) {
            hasGarbled = r.next();
        }
        if (hasGarbled) {
            s.execute("DROP TRIGGER IF EXISTS messages_ad");
            s.execute("DELETE FROM messages WHERE source='IMPORTED' AND instr(text,char(65533))>0");
            s.execute("DELETE FROM files");
            s.execute("INSERT INTO search(search) VALUES('rebuild')");
            s.execute(
                    "CREATE TRIGGER IF NOT EXISTS messages_ad AFTER DELETE ON messages BEGIN INSERT"
                        + " INTO search(search,rowid,text) VALUES('delete',old.id,old.text); END");
        }
        s.execute(
                "INSERT OR REPLACE INTO metadata(key,value)"
                    + " VALUES('import_charset_repair_v1','done')");
    }

    private static void unstarRngMeterProgress(Statement s) throws SQLException {
        try (var r = s.executeQuery("SELECT value FROM metadata WHERE key='rng_meter_unstar_v1'")) {
            if (r.next()) return;
        }
        s.execute(
                "UPDATE messages SET favorite=0 WHERE favorite=1 AND lower(text) LIKE '%rng meter%'"
                    + " AND lower(text) LIKE '%stored xp%'");
        s.execute(
                "INSERT OR REPLACE INTO metadata(key,value) VALUES('rng_meter_unstar_v1','done')");
    }

    public void begin() throws SQLException {
        connection.setAutoCommit(false);
    }

    public void commit() throws SQLException {
        connection.commit();
        connection.setAutoCommit(true);
    }

    public void rollback() throws SQLException {
        connection.rollback();
        connection.setAutoCommit(true);
    }

    public void add(Message m, String importKey) throws SQLException {
        var p = insert;
        p.setLong(1, m.time);
        p.setInt(2, m.offset);
        p.setString(3, m.session);
        p.setString(4, m.account);
        p.setString(5, m.server);
        p.setString(6, m.source);
        p.setString(7, m.text);
        p.setString(8, m.styles);
        p.setBoolean(9, m.estimated);
        p.setString(10, importKey);
        p.setString(11, m.session.split("/", 2)[0]);
        p.setBoolean(12, m.favorite);
        p.executeUpdate();
    }

    public boolean paused() throws SQLException {
        try (var s = connection.createStatement();
                var r = s.executeQuery("SELECT value FROM metadata WHERE key='paused'")) {
            return r.next() && r.getString(1).equals("true");
        }
    }

    public boolean ownsSession(String session) throws SQLException {
        try (var p = connection.prepareStatement("SELECT 1 FROM metadata WHERE key=?")) {
            p.setString(1, "session:" + session);
            try (var r = p.executeQuery()) {
                return r.next();
            }
        }
    }

    public void ownSession(String session) throws SQLException {
        try (var p =
                connection.prepareStatement(
                        "INSERT OR IGNORE INTO metadata(key,value) VALUES(?,'true')")) {
            p.setString(1, "session:" + session);
            p.executeUpdate();
        }
    }

    public void pauseAt(String session, long time, boolean paused) throws SQLException {
        try (var p =
                connection.prepareStatement(
                        "INSERT INTO recording(session,time,paused) VALUES(?,?,?) ON"
                            + " CONFLICT(session,time) DO UPDATE SET paused=excluded.paused")) {
            p.setString(1, session);
            p.setLong(2, time);
            p.setBoolean(3, paused);
            p.executeUpdate();
        }
        if (paused)
            try (var p =
                    connection.prepareStatement(
                            "INSERT OR IGNORE INTO pause_starts(session,time) VALUES(?,?)")) {
                p.setString(1, session);
                p.setLong(2, time);
                p.executeUpdate();
            }
    }

    public boolean pausedAt(String session, long time) throws SQLException {
        try (var p =
                connection.prepareStatement(
                        "SELECT paused FROM recording WHERE session=? AND time<=? ORDER BY time"
                            + " DESC LIMIT 1")) {
            p.setString(1, session);
            p.setLong(2, time);
            try (var r = p.executeQuery()) {
                return r.next() && r.getBoolean(1);
            }
        }
    }

    public boolean pausedDuring(String session, long from, long until) throws SQLException {
        if (pausedAt(session, from)) return true;
        try (var p =
                connection.prepareStatement(
                        "SELECT 1 FROM pause_starts WHERE session=? AND time>=? AND time<?"
                            + " LIMIT 1")) {
            p.setString(1, session);
            p.setLong(2, from);
            p.setLong(3, until);
            try (var r = p.executeQuery()) {
                return r.next();
            }
        }
    }

    public long observed(String session, long second, String logText) throws SQLException {
        try (var p =
                connection.prepareStatement(
                        "SELECT COUNT(*) FROM messages WHERE run=? AND time>=? AND time<? AND"
                            + " replace(replace(text,char(13),'\\r'),char(10),'\\n')=?")) {
            p.setString(1, session);
            p.setLong(2, second);
            p.setLong(3, second + 1000);
            p.setString(4, logText);
            try (var r = p.executeQuery()) {
                return r.next() ? r.getLong(1) : 0;
            }
        }
    }

    public void paused(boolean paused) throws SQLException {
        try (var p =
                connection.prepareStatement(
                        "INSERT INTO metadata(key,value) VALUES('paused',?) ON CONFLICT(key) DO"
                            + " UPDATE SET value=excluded.value")) {
            p.setString(1, Boolean.toString(paused));
            p.executeUpdate();
        }
    }

    public boolean unchanged(Path p, long size, long mtime) throws SQLException {
        try (var q = connection.prepareStatement("SELECT size,mtime FROM files WHERE path=?")) {
            q.setString(1, p.toAbsolutePath().normalize().toString());
            try (var r = q.executeQuery()) {
                return r.next() && r.getLong(1) == size && r.getLong(2) == mtime;
            }
        }
    }

    public void imported(Path p, long size, long mtime) throws SQLException {
        try (var q =
                connection.prepareStatement(
                        "INSERT INTO files(path,size,mtime) VALUES(?,?,?) ON CONFLICT(path) DO"
                            + " UPDATE SET size=excluded.size,mtime=excluded.mtime")) {
            q.setString(1, p.toAbsolutePath().normalize().toString());
            q.setLong(2, size);
            q.setLong(3, mtime);
            q.executeUpdate();
        }
    }

    public List<Message> query(Filter f, int page, int limit) throws SQLException {
        var sql = new StringBuilder("SELECT m.* FROM messages m WHERE 1=1");
        var args = new ArrayList<Object>();
        String text = Objects.requireNonNullElse(f.text, "").strip();
        if (!text.isEmpty()) {
            if (text.codePointCount(0, text.length()) >= 3) {
                sql.append(" AND m.id IN(SELECT rowid FROM search WHERE search MATCH ?)");
                args.add('"' + text.replace("\"", "\"\"") + '"');
            } else {
                sql.append(" AND instr(lower(m.text),lower(?))>0");
                args.add(text);
            }
        }
        if (f.from != null) {
            sql.append(" AND m.time>=?");
            args.add(f.from);
        }
        if (f.until != null) {
            sql.append(" AND m.time<?");
            args.add(f.until);
        }
        if (f.account != null && !f.account.isBlank()) {
            sql.append(" AND instr(lower(m.account),lower(?))>0");
            args.add(f.account);
        }
        if (f.server != null && !f.server.isBlank()) {
            sql.append(" AND instr(lower(m.server),lower(?))>0");
            args.add(f.server);
        }
        if (f.source != null && !f.source.isBlank()) {
            sql.append(" AND m.source=?");
            args.add(f.source);
        }
        if (f.favorites) sql.append(" AND m.favorite=1");
        sql.append(" ORDER BY m.time DESC,m.id DESC LIMIT ? OFFSET ?");
        args.add(limit);
        args.add(Math.max(0, page) * limit);
        try (var p = connection.prepareStatement(sql.toString())) {
            activeQuery = p;
            for (int i = 0; i < args.size(); i++) p.setObject(i + 1, args.get(i));
            return read(p);
        } finally {
            activeQuery = null;
        }
    }

    public List<Message> queryDrops(Filter f, int limit) throws SQLException {
        var sql = new StringBuilder("SELECT m.* FROM messages m WHERE m.source!='PLAYER'");
        var args = new ArrayList<Object>();
        sql.append(
                " AND (lower(m.text) LIKE '%drop!%' OR lower(m.text) LIKE '%catch!%' OR"
                    + " lower(m.text) LIKE '%rng meter%' OR lower(m.text) LIKE '%mythic fish%' OR"
                    + " lower(m.text) LIKE '%dungeon chest%' OR lower(m.text) LIKE"
                    + " '%recombobulator%')");
        String text = Objects.requireNonNullElse(f.text, "").strip();
        if (!text.isEmpty()) {
            if (text.codePointCount(0, text.length()) >= 3) {
                sql.append(" AND m.id IN(SELECT rowid FROM search WHERE search MATCH ?)");
                args.add('"' + text.replace("\"", "\"\"") + '"');
            } else {
                sql.append(" AND instr(lower(m.text),lower(?))>0");
                args.add(text);
            }
        }
        if (f.from != null) {
            sql.append(" AND m.time>=?");
            args.add(f.from);
        }
        if (f.until != null) {
            sql.append(" AND m.time<?");
            args.add(f.until);
        }
        if (f.account != null && !f.account.isBlank()) {
            sql.append(" AND instr(lower(m.account),lower(?))>0");
            args.add(f.account);
        }
        if (f.server != null && !f.server.isBlank()) {
            sql.append(" AND instr(lower(m.server),lower(?))>0");
            args.add(f.server);
        }
        if (f.source != null && !f.source.isBlank()) {
            sql.append(" AND m.source=?");
            args.add(f.source);
        }
        if (f.favorites) sql.append(" AND m.favorite=1");
        sql.append(" ORDER BY m.time DESC,m.id DESC LIMIT ?");
        args.add(Math.max(1, limit));
        try (var p = connection.prepareStatement(sql.toString())) {
            activeQuery = p;
            for (int i = 0; i < args.size(); i++) p.setObject(i + 1, args.get(i));
            return read(p);
        } finally {
            activeQuery = null;
        }
    }

    /**
     * SQLite's connection interrupt is safe from another thread and does not wait for the query.
     */
    public void cancelQuery() {
        var query = activeQuery;
        if (query != null)
            try {
                query.cancel();
            } catch (SQLException ignored) {
            }
    }

    public List<Message> context(Message anchor, int radius) throws SQLException {
        var result = new ArrayList<Message>();
        try (var p =
                connection.prepareStatement(
                        "SELECT * FROM messages WHERE session=? AND server=? AND (time<? OR (time=?"
                            + " AND id<?)) ORDER BY time DESC,id DESC LIMIT ?")) {
            p.setString(1, anchor.session);
            p.setString(2, anchor.server);
            p.setLong(3, anchor.time);
            p.setLong(4, anchor.time);
            p.setLong(5, anchor.id);
            p.setInt(6, radius);
            result.addAll(cancellableRead(p));
        }
        Collections.reverse(result);
        result.add(anchor);
        try (var p =
                connection.prepareStatement(
                        "SELECT * FROM messages WHERE session=? AND server=? AND (time>? OR (time=?"
                            + " AND id>?)) ORDER BY time,id LIMIT ?")) {
            p.setString(1, anchor.session);
            p.setString(2, anchor.server);
            p.setLong(3, anchor.time);
            p.setLong(4, anchor.time);
            p.setLong(5, anchor.id);
            p.setInt(6, radius);
            result.addAll(cancellableRead(p));
        }
        return result;
    }

    private List<Message> cancellableRead(PreparedStatement p) throws SQLException {
        activeQuery = p;
        try {
            return read(p);
        } finally {
            activeQuery = null;
        }
    }

    public void favorite(Collection<Long> ids, boolean value) throws SQLException {
        try (var p = connection.prepareStatement("UPDATE messages SET favorite=? WHERE id=?")) {
            for (long id : ids) {
                p.setBoolean(1, value);
                p.setLong(2, id);
                p.addBatch();
            }
            p.executeBatch();
        }
    }

    private static List<Message> read(PreparedStatement p) throws SQLException {
        var result = new ArrayList<Message>();
        try (var r = p.executeQuery()) {
            while (r.next())
                result.add(
                        new Message(
                                r.getLong("id"),
                                r.getLong("time"),
                                r.getInt("offset"),
                                r.getString("session"),
                                r.getString("account"),
                                r.getString("server"),
                                r.getString("source"),
                                r.getString("text"),
                                r.getString("styles"),
                                r.getBoolean("estimated"),
                                r.getBoolean("favorite")));
        }
        return result;
    }

    public void close() throws SQLException {
        insert.close();
        connection.close();
    }
}
