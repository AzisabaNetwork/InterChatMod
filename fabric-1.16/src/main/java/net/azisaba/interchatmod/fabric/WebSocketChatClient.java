package net.azisaba.interchatmod.fabric;

import com.google.common.net.InetAddresses;
import net.azisaba.interchatmod.common.AbstractWebSocketChatClient;
import net.azisaba.interchatmod.common.InterChatMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.NotNull;

import javax.net.SocketFactory;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocketFactory;
import java.net.URI;
import java.util.Collections;
import java.util.TimerTask;

public class WebSocketChatClient extends AbstractWebSocketChatClient {
    public WebSocketChatClient(@NotNull InterChatMod mod, @NotNull URI uri) {
        super(mod, uri);
    }

    @Override
    public void setSocketFactory(SocketFactory factory) {
        if (factory instanceof SSLSocketFactory) {
            URI uri = getURI();
            factory = new WebSocketTlsSocketFactory((SSLSocketFactory) factory, uri);
        }
        super.setSocketFactory(factory);
    }

    @Override
    protected void onSetSSLParameters(SSLParameters parameters) {
        super.onSetSSLParameters(parameters);
        String host = getURI().getHost();
        // Java 8 can omit SNI when the WebSocket library starts with an unbound SSL socket.
        if (host != null && !host.startsWith("[") && !InetAddresses.isInetAddress(host)) {
            parameters.setServerNames(Collections.singletonList(new SNIHostName(host)));
        }
    }

    @Override
    protected boolean isInAzisaba() {
        return Mod.isInAzisaba();
    }

    @Override
    protected void trySwitch() {
        Mod.instance.trySwitch();
    }

    @Override
    protected void scheduleReconnect() {
        Mod.instance.getTimer().schedule(new TimerTask() {
            @Override
            public void run() {
                if (Mod.instance.isCurrentStream(WebSocketChatClient.this)) {
                    Mod.instance.reconnect();
                }
            }
        }, 5000);
    }

    @Override
    protected void sendJsonMessage(String json) {
        sendMessage(Text.Serializer.fromJson(json));
    }

    private void sendMessage(Text text) {
        if (text == null) return;
        Mod.instance.getLogger().info("[WS] {}", text.getString());
        if (ModConfig.hideEverything) return;
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) return;
        player.sendMessage(text, false);
    }
}
