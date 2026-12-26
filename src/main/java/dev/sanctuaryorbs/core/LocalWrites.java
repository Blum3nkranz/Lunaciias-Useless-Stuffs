package dev.sanctuaryorbs.core;

import com.google.gson.JsonElement;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Serial disk writer. Callers transfer owned JSON snapshots; no game objects run on this thread.
 */
public final class LocalWrites {
    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(r -> {
                var thread = new Thread(r, "LUS local snapshots");
                thread.setDaemon(true);
                return thread;
            });
    private static final ArrayDeque<Job> QUEUE = new ArrayDeque<>();
    private static final Map<Path, Job> REPLACEMENTS = new HashMap<>();
    private static boolean working;

    private static final class Job {
        final Path path;
        final boolean append;
        JsonElement json;
        final List<CompletableFuture<Void>> completions = new ArrayList<>();

        Job(Path path, JsonElement json, boolean append) {
            this.path = path;
            this.json = json;
            this.append = append;
        }
    }

    private LocalWrites() {}

    public static CompletableFuture<Void> replace(Path file, JsonElement ownedSnapshot) {
        return enqueue(file, ownedSnapshot, false);
    }

    public static CompletableFuture<Void> append(Path file, JsonElement ownedSnapshot) {
        return enqueue(file, ownedSnapshot, true);
    }

    private static synchronized CompletableFuture<Void> enqueue(
            Path file, JsonElement snapshot, boolean append) {
        Path path = file.toAbsolutePath().normalize();
        var completion = new CompletableFuture<Void>();
        Job job = append ? null : REPLACEMENTS.get(path);
        if (job == null) {
            job = new Job(path, snapshot, append);
            QUEUE.addLast(job);
            if (!append) REPLACEMENTS.put(path, job);
        } else job.json = snapshot;
        job.completions.add(completion);
        if (!working) {
            working = true;
            WORKER.execute(LocalWrites::drain);
        }
        return completion;
    }

    private static void drain() {
        while (true) {
            Job job;
            var batch = new ArrayList<Job>();
            synchronized (LocalWrites.class) {
                job = QUEUE.pollFirst();
                if (job == null) {
                    working = false;
                    LocalWrites.class.notifyAll();
                    return;
                }
                if (!job.append) REPLACEMENTS.remove(job.path);
                batch.add(job);
                while (job.append
                        && batch.size() < 64
                        && !QUEUE.isEmpty()
                        && QUEUE.peekFirst().append
                        && QUEUE.peekFirst().path.equals(job.path)) batch.add(QUEUE.removeFirst());
            }
            try {
                Files.createDirectories(job.path.getParent());
                if (job.append) {
                    var text = new StringBuilder();
                    for (var entry : batch) text.append(entry.json).append('\n');
                    Files.writeString(
                            job.path, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } else {
                    var temp = job.path.resolveSibling(job.path.getFileName() + ".tmp");
                    Files.writeString(temp, job.json.toString());
                    try {
                        Files.move(
                                temp,
                                job.path,
                                StandardCopyOption.REPLACE_EXISTING,
                                StandardCopyOption.ATOMIC_MOVE);
                    } catch (AtomicMoveNotSupportedException ex) {
                        Files.move(temp, job.path, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                for (var entry : batch) entry.completions.forEach(f -> f.complete(null));
            } catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger("lus-storage")
                        .error("Cannot write local snapshot {}", job.path, ex);
                for (var entry : batch) entry.completions.forEach(f -> f.completeExceptionally(ex));
            }
        }
    }

    /** Used at client shutdown and in persistence tests, never by a rendering/tick path. */
    public static synchronized void await() {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (working) {
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) throw new IllegalStateException("Timed out saving LUS snapshots");
            try {
                TimeUnit.NANOSECONDS.timedWait(LocalWrites.class, remaining);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
        }
    }
}
