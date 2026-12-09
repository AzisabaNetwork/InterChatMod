package net.azisaba.interchatmod.common;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public abstract class AuthenticatedInterChatMod extends InterChatMod {
    public static final String API_HOST = "interchat-api.azisaba.net";
    public static final String VERIFY_HOST = "interchat-verify.azisaba.net";

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "InterChat authentication");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean reconnectQueued = new AtomicBoolean();
    private final AtomicBoolean accountOperation = new AtomicBoolean();
    private InterChatSession session;
    private String sessionHost;
    private UUID sessionPlayer;

    protected abstract UUID accountId();

    private synchronized InterChatSession session(String host) throws IOException {
        UUID player = accountId();
        if (player == null) throw new IOException("Minecraft account UUID unavailable");
        if (session == null || !host.equals(sessionHost) || !player.equals(sessionPlayer)) {
            session = new InterChatSession(host, player, Paths.get("config", "interchat-sessions"), tlsSocketFactory(host));
            sessionHost = host;
            sessionPlayer = player;
        }
        return session;
    }

    @Override
    protected final String credential(String host) throws IOException {
        return session(host).accessToken();
    }

    @Override
    public final void accessRejected(String token) {
        synchronized (this) {
            if (session != null) session.invalidateAccess(token);
        }
    }

    @Override
    public final void reconnect() {
        if (!reconnectQueued.compareAndSet(false, true)) return;
        worker.execute(() -> {
            reconnectQueued.set(false);
            super.reconnect();
        });
    }

    protected final boolean link(String host, Verification verification, Consumer<String> result) {
        return accountTask(() -> {
            InterChatSession target = session(host);
            InterChatSession.Request request = target.begin();
            target.exchange(request, verification.run(request));
            reconnect();
            return "interchat.auth.linked";
        }, result);
    }

    protected final void unlink(String host, Consumer<String> result) {
        accountTask(() -> {
            session(host).revoke();
            closeStream();
            return "interchat.auth.unlinked";
        }, result);
    }

    private boolean accountTask(AccountTask task, Consumer<String> result) {
        if (!accountOperation.compareAndSet(false, true)) return false;
        worker.execute(() -> {
            String message;
            try {
                message = task.run();
            } catch (VerificationFailure e) {
                getLogger().warn("InterChat verification login ended at {}", e.getMessage());
                message = "interchat.auth.login." + e.getMessage();
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                e.printStackTrace();
                message = "interchat.auth.failed";
            } finally {
                accountOperation.set(false);
            }
            result.accept(message);
        });
        return true;
    }

    @FunctionalInterface
    public interface Verification {
        String run(InterChatSession.Request request) throws Exception;
    }

    public static final class VerificationFailure extends IOException {
        public VerificationFailure(String reason) {
            super(reason);
        }
    }

    @FunctionalInterface
    private interface AccountTask {
        String run() throws Exception;
    }
}
