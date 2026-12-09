package net.azisaba.interchatmod.fabric;

import javax.net.SocketFactory;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;

final class WebSocketTlsSocketFactory extends SocketFactory {
    private final SSLSocketFactory delegate;
    private final String host;
    private final int port;

    WebSocketTlsSocketFactory(SSLSocketFactory delegate, URI uri) {
        this.delegate = delegate;
        host = uri.getHost();
        port = uri.getPort() == -1 ? 443 : uri.getPort();
    }

    @Override
    public Socket createSocket() throws IOException {
        Socket transport = new Socket();
        try {
            transport.connect(new InetSocketAddress(host, port), 10_000);
            // Java-WebSocket calls the no-arg factory method. Supply the DNS name as the TLS peer name.
            return delegate.createSocket(transport, host, port, true);
        } catch (IOException | RuntimeException e) {
            try {
                transport.close();
            } catch (IOException closeError) {
                e.addSuppressed(closeError);
            }
            throw e;
        }
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        return delegate.createSocket(host, port);
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
        return delegate.createSocket(host, port, local, localPort);
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        return delegate.createSocket(host, port);
    }

    @Override
    public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
        return delegate.createSocket(host, port, local, localPort);
    }
}
