package cc.blynk.server.transport;

import cc.blynk.utils.properties.ServerProperties;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.ServerChannel;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollIoHandler;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.Closeable;

/**
 * Used in order to re-use EventLoopGroups, this is done for performance reasons.
 * To create less threads and minimize memory footprint (recommended way by netty devs)
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 25.04.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class TransportTypeHolder implements Closeable {

    private static final Logger log = LogManager.getLogger(TransportTypeHolder.class);

    public final EventLoopGroup bossGroup;
    public final EventLoopGroup workerGroup;
    public final Class<? extends ServerChannel> channelClass;

    public TransportTypeHolder(ServerProperties serverProperties) {
        this(serverProperties.getIntProperty("server.worker.threads", Runtime.getRuntime().availableProcessors() * 2));
    }

    private TransportTypeHolder(int workerThreads) {
        IoHandlerFactory ioHandlerFactory;
        if (Epoll.isAvailable()) {
            log.info("Using native epoll transport.");
            ioHandlerFactory = EpollIoHandler.newFactory();
            channelClass = EpollServerSocketChannel.class;
        } else {
            ioHandlerFactory = NioIoHandler.newFactory();
            channelClass = NioServerSocketChannel.class;
        }
        bossGroup = new MultiThreadIoEventLoopGroup(1, ioHandlerFactory);
        workerGroup = new MultiThreadIoEventLoopGroup(workerThreads, ioHandlerFactory);
    }

    @Override
    public void close() {
        System.out.println("Stopping Transport Holder...");
        if (bossGroup != null) {
            bossGroup.shutdownGracefully();
        }
        if (workerGroup != null) {
            workerGroup.shutdownGracefully();
        }
    }

}
