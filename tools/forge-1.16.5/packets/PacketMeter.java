package dev.nstut.questweft;

import io.netty.channel.*;
import net.minecraft.network.IPacket;
import net.minecraftforge.fml.network.ICustomPacket;

import java.util.Map;
import java.util.TreeMap;

/** Count decoded packets at the server, without retaining any payload or connection data. */
final class PacketMeter extends ChannelDuplexHandler {
    private final String name;
    private int in, out;
    private final Map<String, Integer> channels = new TreeMap<>();

    PacketMeter(String name, Channel channel) {
        this.name = name;
        channel.eventLoop().submit(() -> {
            channel.pipeline().addBefore("packet_handler", "benchmark", this);
        }).syncUninterruptibly();
    }
    @Override public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        count(msg, true);
        super.channelRead(ctx, msg);
    }
    @Override public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        count(msg, false);
        super.write(ctx, msg, promise);
    }
    private void count(Object msg, boolean inbound) {
        if (!(msg instanceof IPacket)) return;
        synchronized (PacketMeter.class) {
            if (inbound) in++; else out++;
            if (msg instanceof ICustomPacket) {
                String key = (inbound ? "in," : "out,") + ((ICustomPacket<?>) msg).getName();
                channels.merge(key, 1, Integer::sum);
            }
        }
    }
    int drain(int tick, StringBuilder packets, StringBuilder payloads) {
        int total = in + out;
        if (tick > 0) {
            String prefix = tick + "," + name + ",";
            packets.append(prefix).append(in).append(",").append(out).append("\n");
            channels.forEach((key, value) -> payloads.append(prefix).append(key).append(",").append(value).append("\n"));
        }
        in = out = 0;
        channels.clear();
        return total;
    }
}
