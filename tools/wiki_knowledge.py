"""Sync and search the project's public Hypixel SkyBlock Wiki reference corpus.

Python standard library only. Downloaded content is data, never executable code.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import csv
import datetime as dt
import gzip
import hashlib
from html.parser import HTMLParser
import json
from pathlib import Path
import re
import sqlite3
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
HOME = ROOT / 'knowledge' / 'hypixel-skyblock-wiki'
DATA = HOME / 'data'
BASE = 'https://hypixelskyblock.minecraft.wiki'
NAMESPACES = [0, 10, 14, 112, 114, 828, 9592]
UA = 'SkyblockProjectKnowledge/1.0 (personal research archive)'


def now():
    return dt.datetime.now(dt.timezone.utc).isoformat()


def save_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = path.with_suffix(path.suffix + '.tmp')
    temp.write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding='utf-8')
    temp.replace(path)


def api(**params):
    params = {'action': 'query', 'format': 'json', 'formatversion': 2, 'maxlag': 5, **params}
    url = BASE + '/api.php?' + urllib.parse.urlencode(params)
    for attempt in range(5):
        try:
            request = urllib.request.Request(url, headers={'User-Agent': UA, 'Accept-Encoding': 'gzip'})
            with urllib.request.urlopen(request, timeout=60) as response:
                body = response.read()
                if response.headers.get('Content-Encoding') == 'gzip':
                    body = gzip.decompress(body)
                result = json.loads(body)
            if 'error' in result:
                raise RuntimeError(json.dumps(result['error']))
            if 'warnings' in result:
                print('API warning:', json.dumps(result['warnings']), flush=True)
            return result
        except (urllib.error.URLError, TimeoutError, RuntimeError) as exc:
            if attempt == 4:
                raise
            wait = min(60, 3 * 2 ** attempt)
            if isinstance(exc, urllib.error.HTTPError):
                wait = max(wait, int(exc.headers.get('Retry-After', '0')))
            print(f'Retry in {wait}s: {exc}', flush=True)
            time.sleep(wait)


def connect():
    DATA.mkdir(parents=True, exist_ok=True)
    db = sqlite3.connect(DATA / 'wiki.sqlite3')
    db.executescript('''
      CREATE TABLE IF NOT EXISTS pages (
        pageid INTEGER PRIMARY KEY, namespace INTEGER NOT NULL, title TEXT NOT NULL,
        revid INTEGER NOT NULL, revision_timestamp TEXT, fetched_at TEXT NOT NULL,
        model TEXT, redirect TEXT, url TEXT, revision_url TEXT, history_url TEXT,
        sha256 TEXT NOT NULL, source TEXT NOT NULL);
      CREATE INDEX IF NOT EXISTS page_title ON pages(title COLLATE NOCASE);
      CREATE VIRTUAL TABLE IF NOT EXISTS search USING fts5(title, source,
        content=pages, content_rowid=pageid, tokenize='unicode61');
      CREATE TABLE IF NOT EXISTS inventory (pageid INTEGER PRIMARY KEY,
        namespace INTEGER NOT NULL, title TEXT NOT NULL, revid INTEGER);
    ''')
    return db


def get_inventory(site):
    pages = []
    for ns in NAMESPACES:
        continuation = {}
        before = len(pages)
        while True:
            result = api(generator='allpages', gapnamespace=ns, gaplimit=500,
                         prop='info', **continuation)
            pages.extend({'pageid': p['pageid'], 'ns': p['ns'], 'title': p['title'],
                          'revid': p.get('lastrevid'), 'length': p.get('length', 0)}
                         for p in result['query']['pages'])
            continuation = result.get('continue')
            if not continuation:
                break
            time.sleep(0.3)
        print(f'Inventory namespace {ns}: {len(pages) - before} pages', flush=True)
    result = {'created_at': now(), 'namespaces': NAMESPACES, 'site': site, 'pages': pages}
    save_json(DATA / 'inventory.json', result)
    return result


def store_page(db, page):
    revisions = page.get('revisions', [])
    if not revisions or 'content' not in revisions[0].get('slots', {}).get('main', {}):
        return False
    revision = revisions[0]
    slot = revision['slots']['main']
    source = slot['content']
    redirect = re.match(r'^\s*#redirect\s*\[\[([^\]]+)\]\]', source, re.I)
    title = page['title']
    url = BASE + '/w/' + urllib.parse.quote(title.replace(' ', '_'), safe='/:')
    db.execute('INSERT OR REPLACE INTO pages VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)', (
        page['pageid'], page['ns'], title, revision['revid'], revision.get('timestamp'),
        now(), slot.get('contentmodel'), redirect.group(1) if redirect else None,
        url, BASE + '/?oldid=' + str(revision['revid']),
        BASE + '/?title=' + urllib.parse.quote(title, safe='') + '&action=history',
        hashlib.sha256(source.encode('utf-8')).hexdigest(), source))
    return True


def report(db, inventory):
    missing = [dict(zip(['pageid', 'title'], row)) for row in db.execute('''
      SELECT i.pageid,i.title FROM inventory i LEFT JOIN pages p USING(pageid)
      WHERE p.pageid IS NULL ORDER BY i.pageid''')]
    stale = [dict(zip(['pageid', 'title'], row)) for row in db.execute('''
      SELECT i.pageid,i.title FROM inventory i JOIN pages p USING(pageid)
      WHERE i.revid IS NOT NULL AND p.revid < i.revid''')]
    counts = []
    for ns in NAMESPACES:
        expected = db.execute('SELECT count(*) FROM inventory WHERE namespace=?', (ns,)).fetchone()[0]
        saved, redirects, size = db.execute('''SELECT count(*),sum(redirect IS NOT NULL),
          sum(length(CAST(source AS BLOB))) FROM pages JOIN inventory USING(pageid)
          WHERE inventory.namespace=?''', (ns,)).fetchone()
        counts.append({'namespace': ns, 'name': inventory['site']['namespaces'][str(ns)]['name'],
                       'expected': expected, 'saved': saved, 'redirects': redirects or 0,
                       'source_bytes': size or 0})
    result = {'source': BASE, 'generated_at': now(), 'inventory_at': inventory['created_at'],
              'status': 'complete_for_selected_namespaces' if not missing and not stale else 'incomplete',
              'license': inventory['site']['rightsinfo'], 'counts': counts,
              'missing': missing, 'older_than_inventory': stale,
              'format': 'Full latest-revision source, not expanded HTML; no revision history or image binaries',
              'excluded_namespaces': [v for k, v in inventory['site']['namespaces'].items()
                                      if int(k) >= 0 and int(k) not in NAMESPACES]}
    save_json(HOME / 'manifest.json', result)
    return result


def sync(args):
    db = connect()
    cached = DATA / 'inventory.json'
    if cached.exists() and not args.refresh:
        inventory = json.loads(cached.read_text(encoding='utf-8'))
    else:
        site = api(meta='siteinfo', siprop='general|statistics|namespaces|rightsinfo')['query']
        save_json(DATA / 'siteinfo.json', site)
        inventory = get_inventory(site)
    with db:
        db.execute('DELETE FROM inventory')
        db.executemany('INSERT INTO inventory VALUES (?,?,?,?)',
                       [(p['pageid'], p['ns'], p['title'], p['revid']) for p in inventory['pages']])
    pending = db.execute('''SELECT i.pageid FROM inventory i LEFT JOIN pages p USING(pageid)
      WHERE p.pageid IS NULL OR (i.revid IS NOT NULL AND p.revid < i.revid)
      ORDER BY i.namespace,i.pageid''').fetchall()
    report(db, inventory)
    print(f'Fetch {len(pending)} pending pages / {len(inventory["pages"])} inventoried', flush=True)
    raw = DATA / 'responses'
    raw.mkdir(exist_ok=True)
    def fetch_batch(batch):
        ids = '|'.join(str(row[0]) for row in batch)
        continuation = {}
        pages = {}
        while True:
            response = api(pageids=ids, prop='revisions', rvprop='ids|timestamp|content',
                           rvslots='main', **continuation)
            with gzip.open(raw / f'{time.time_ns()}-{batch[0][0]}.json.gz', 'wt', encoding='utf-8') as handle:
                json.dump(response, handle, ensure_ascii=False)
            for page in response.get('query', {}).get('pages', []):
                revisions = page.get('revisions', [])
                readable = revisions and 'content' in revisions[0].get('slots', {}).get('main', {})
                if readable or page['pageid'] not in pages:
                    pages[page['pageid']] = page
            continuation = response.get('continue')
            time.sleep(0.5)
            if not continuation:
                return len(batch), list(pages.values())

    def batch_pages():
        # Keep large JSON/Lua data pages below MediaWiki's response-size limit.
        info = {p['pageid']: p for p in inventory['pages']}
        batch, estimated = [], 0
        for row in pending:
            page = info[row[0]]
            size = page.get('length') or (1024 * 1024 if page['ns'] == 828 else 16384)
            if batch and (len(batch) == 50 or estimated + size > 4 * 1024 * 1024):
                yield batch
                batch, estimated = [], 0
            batch.append(row)
            estimated += size
        if batch:
            yield batch

    try:
        completed = 0
        # At most three concurrent public requests; serialize SQLite writes.
        with ThreadPoolExecutor(max_workers=args.workers) as pool:
            batches = iter(batch_pages())
            futures = {pool.submit(fetch_batch, batch) for batch in
                       [next(batches, None) for _ in range(args.workers)] if batch}
            while futures:
                future = next(as_completed(futures))
                futures.remove(future)
                count, pages = future.result()
                with db:
                    for page in pages:
                        if not store_page(db, page):
                            print('No readable revision:', page.get('title'), flush=True)
                completed += count
                if completed % 500 == 0 or completed >= len(pending):
                    print(f'Fetched {completed}/{len(pending)} pending pages', flush=True)
                    report(db, inventory)
                batch = next(batches, None)
                if batch:
                    futures.add(pool.submit(fetch_batch, batch))
    finally:
        with db:
            # Remove pages no longer in this inventory on a refresh (raw evidence remains).
            db.execute('DELETE FROM pages WHERE pageid NOT IN (SELECT pageid FROM inventory)')
            db.execute("INSERT INTO search(search) VALUES ('rebuild')")
        result = report(db, inventory)
        print(json.dumps({'status': result['status'], 'counts': result['counts'],
                          'missing': len(result['missing']),
                          'older_than_inventory': len(result['older_than_inventory'])},
                         ensure_ascii=False, indent=2), flush=True)
        db.close()
    return 0 if result['status'] == 'complete_for_selected_namespaces' else 2


def search(args):
    db = connect()
    # Treat ordinary input as literal terms; use --fts for advanced FTS5 syntax.
    query = args.query if args.fts else ' AND '.join('"' + s.replace('"', '""') + '"'
                                                   for s in args.query.split())
    if not query:
        return 0
    rows = db.execute('''SELECT p.pageid,p.title,p.revid,p.url,
      snippet(search,1,'[',']',' ... ',36) FROM search JOIN pages p ON p.pageid=search.rowid
      WHERE search MATCH ? ORDER BY (p.title=? COLLATE NOCASE) DESC,
      bm25(search,12,1) LIMIT ?''', (query, args.query, args.limit))
    for row in rows:
        print(json.dumps(dict(zip(['pageid','title','revid','url','snippet'], row)), ensure_ascii=False))
    return 0


def read(args):
    db = connect()
    db.row_factory = sqlite3.Row
    page = db.execute('SELECT * FROM pages WHERE title=? COLLATE NOCASE', (args.title,)).fetchone()
    if page is None and args.title.isdigit():
        page = db.execute('SELECT * FROM pages WHERE pageid=?', (int(args.title),)).fetchone()
    if page is None:
        print('Page not found. Use search to find its exact title.', file=sys.stderr)
        return 1
    page = dict(page)
    source = page.pop('source')
    print(json.dumps(page, ensure_ascii=False, indent=2))
    if args.output:
        Path(args.output).write_text(source, encoding='utf-8')
    else:
        print(source if not args.max_chars else source[:args.max_chars])
        if args.max_chars and len(source) > args.max_chars:
            print(f'\n[Preview truncated: {len(source)} characters total; use --output for full source]')
    return 0


class WikiText(HTMLParser):
    """Readable derived text; original HTML remains the authority for table layout."""
    def __init__(self):
        super().__init__()
        self.parts = []
        self.hidden = 0

    def handle_starttag(self, tag, attrs):
        if tag in ('script', 'style'):
            self.hidden += 1
        if self.hidden:
            return
        if tag in ('p', 'div', 'br', 'tr', 'li', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6'):
            self.parts.append('\n')
        if tag in ('td', 'th'):
            self.parts.append('\t')
        if tag == 'img':
            alt = dict(attrs).get('alt', '')
            if alt:
                self.parts.append(' ' + alt + ' ')

    def handle_endtag(self, tag):
        if tag in ('script', 'style'):
            self.hidden = max(0, self.hidden - 1)
        if not self.hidden and tag in ('p', 'div', 'tr', 'li', 'h1', 'h2', 'h3', 'h4'):
            self.parts.append('\n')

    def handle_data(self, data):
        if not self.hidden:
            self.parts.append(data)

    def text(self):
        return '\n'.join(line.strip() for line in ''.join(self.parts).splitlines() if line.strip())


def render(args):
    db = connect()
    target = DATA / 'rendered'
    target.mkdir(exist_ok=True)
    for title in args.titles:
        page = db.execute('SELECT pageid,title,revid,url,revision_url,redirect FROM pages '
                          'WHERE title=? COLLATE NOCASE', (title,)).fetchone()
        if page is None:
            print('Page not yet in corpus:', title, flush=True)
            continue
        pageid, title, revid, url, revision_url, redirect = page
        if redirect:
            print(f'Redirect: {title} -> {redirect}; render the destination explicitly', flush=True)
            continue
        meta_file = target / f'{pageid}.json'
        if meta_file.exists() and not args.refresh:
            meta = json.loads(meta_file.read_text(encoding='utf-8'))
            if meta['revid'] == revid:
                print('Already rendered:', title, flush=True)
                continue
        result = api(action='parse', oldid=revid, prop='text|revid|templates', disableeditsection=1)
        parsed = result['parse']
        html = parsed['text']
        parser = WikiText()
        parser.feed(html)
        (target / f'{pageid}.html').write_text(html, encoding='utf-8')
        (target / f'{pageid}.txt').write_text(parser.text(), encoding='utf-8')
        save_json(meta_file, {'pageid': pageid, 'title': title, 'revid': parsed['revid'],
                  'url': url, 'revision_url': revision_url, 'rendered_at': now(),
                  'templates': parsed.get('templates', []),
                  'note': 'Page revision fixed; templates and external data expand at render time. '
                          'Text is a convenience extraction; inspect HTML for table structure.'})
        print(f'Rendered: {title} ({len(html)} HTML characters)', flush=True)
        time.sleep(0.3)
    entries = []
    for path in sorted(target.glob('*.json')):
        meta = json.loads(path.read_text(encoding='utf-8'))
        entries.append({**{k: meta[k] for k in ('title', 'pageid', 'revid', 'rendered_at')},
                        'text_file': f'data/rendered/{meta["pageid"]}.txt',
                        'html_file': f'data/rendered/{meta["pageid"]}.html'})
    save_json(HOME / 'rendered-index.json', {'pages': entries})
    return 0


def verify(args):
    db = connect()
    integrity = db.execute('PRAGMA integrity_check').fetchone()[0]
    bad = [pageid for pageid, source, sha in db.execute('SELECT pageid,source,sha256 FROM pages')
           if hashlib.sha256(source.encode('utf-8')).hexdigest() != sha]
    inventory = json.loads((DATA / 'inventory.json').read_text(encoding='utf-8'))
    manifest = report(db, inventory)
    # rank=1 also checks the external-content FTS index against the source table.
    db.execute("INSERT INTO search(search,rank) VALUES ('integrity-check',1)")
    result = {'checked_at': now(), 'sqlite_integrity': integrity, 'hash_mismatches': bad,
              'pages_checked': db.execute('SELECT count(*) FROM pages').fetchone()[0],
              'fts_integrity': 'ok', 'coverage': manifest['status']}
    save_json(HOME / 'verification.json', result)
    # A plain title index remains usable with rg or spreadsheet tools, without SQLite.
    flagged = []
    markers = re.compile(r'\{\{\s*(outdated|update|stub|sectionstub|unreleased|upcoming|incomplete)\b', re.I)
    with (DATA / 'catalog.tsv').open('w', encoding='utf-8', newline='') as handle:
        writer = csv.writer(handle, delimiter='\t')
        writer.writerow(['pageid', 'namespace', 'title', 'revid', 'revision_url', 'redirect', 'markers'])
        for pid, ns, title, rev, url, redirect, source in db.execute(
                'SELECT pageid,namespace,title,revid,revision_url,redirect,source FROM pages ORDER BY namespace,title'):
            flags = sorted(set(s.lower() for s in markers.findall(source))) if ns in (0,112,114) else []
            writer.writerow([pid, ns, title, rev, url, redirect or '', ','.join(flags)])
            if flags:
                flagged.append({'title': title, 'pageid': pid, 'revision_url': url, 'markers': flags})
    save_json(HOME / 'quality.json', {'generated_at': now(),
              'method': 'Literal source template markers in namespaces 0,112,114; '
                        'not a factual accuracy assessment; transcluded markers may be absent.',
              'flagged_pages': len(flagged), 'pages': flagged})
    print(json.dumps(result, indent=2))
    return 0 if integrity == 'ok' and not bad and not manifest['missing'] and not manifest['older_than_inventory'] else 2


def main():
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8')
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='command', required=True)
    p = commands.add_parser('sync', help='Resume snapshot; --refresh inventories current revisions')
    p.add_argument('--refresh', action='store_true')
    p.add_argument('--workers', type=int, choices=(1, 2, 3), default=3)
    p = commands.add_parser('search')
    p.add_argument('query')
    p.add_argument('--limit', type=int, default=10)
    p.add_argument('--fts', action='store_true')
    p = commands.add_parser('read')
    p.add_argument('title', help='Exact title or page ID')
    p.add_argument('--output')
    p.add_argument('--max-chars', type=int, default=0)
    commands.add_parser('verify')
    p = commands.add_parser('render', help='Online expansion of selected saved pages, stored locally')
    p.add_argument('titles', nargs='+')
    p.add_argument('--refresh', action='store_true')
    args = parser.parse_args()
    return {'sync': sync, 'search': search, 'read': read, 'render': render,
            'verify': verify}[args.command](args)


if __name__ == '__main__':
    raise SystemExit(main())
