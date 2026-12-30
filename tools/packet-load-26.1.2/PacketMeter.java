package dev.nstut.questweft;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.PacketDecoder;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.Utf8String;
import net.minecraft.network.VarInt;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.server.level.ServerPlayer;

/**
 * Per TCP player, server perspective, PLAY phase only. Bytes include the packet ID
 * and body, excluding framing, compression and encryption. Custom payload categories
 * use the outer channel ID on the wire, not the contents of any wrapped messages.
 */
final class PacketMeter {
    record Count(long packets, long bytes) {
        Count minus(Count old) { return new Count(packets - old.packets, bytes - old.bytes); }
    }

    record Snapshot(Count inbound, Count outbound, Count ftbInbound, Count ftbOutbound,
                    Count questweftInbound, Count questweftOutbound) {
        Snapshot minus(Snapshot old) {
            return new Snapshot(inbound.minus(old.inbound), outbound.minus(old.outbound),
                    ftbInbound.minus(old.ftbInbound), ftbOutbound.minus(old.ftbOutbound),
                    questweftInbound.minus(old.questweftInbound), questweftOutbound.minus(old.questweftOutbound));
        }
    }

    private static int payloadId(ProtocolInfo.DetailsProvider protocol, PacketType<?> type) {
        int[] id = {-1};
        protocol.details().listPackets((packet, index) -> {
            if (type.equals(packet)) id[0] = index;
        });
        if (id[0] < 0) throw new IllegalStateException("No PLAY packet ID for " + type);
        return id[0];
    }

    private static final class Counter {
        long packets, bytes;
        void add(int size) { packets++; bytes += size; }
        Count read() { return new Count(packets, bytes); }
    }

    private static final class Traffic {
        final int payloadId;
        final Counter total = new Counter(), ftb = new Counter(), questweft = new Counter();
        Traffic(int payloadId) { this.payloadId = payloadId; }
    }

    private final Traffic in = new Traffic(payloadId(GameProtocols.SERVERBOUND_TEMPLATE,
            CommonPacketTypes.SERVERBOUND_CUSTOM_PAYLOAD));
    private final Traffic out = new Traffic(payloadId(GameProtocols.CLIENTBOUND_TEMPLATE,
            CommonPacketTypes.CLIENTBOUND_CUSTOM_PAYLOAD));
    private RuntimeException failure;

    synchronized Snapshot snapshot() {
        if (failure != null) throw new IllegalStateException("Unable to classify PLAY packet", failure);
        return new Snapshot(in.total.read(), out.total.read(), in.ftb.read(), out.ftb.read(),
                in.questweft.read(), out.questweft.read());
    }

    private synchronized void observe(Traffic traffic, Object message) {
        if (failure != null) return;
        try {
            ByteBuf packet = ((ByteBuf) message).duplicate();
            int size = packet.readableBytes();
            if (size == 0) return; // Netty empty flush marker
            traffic.total.add(size);
            if (VarInt.read(packet) != traffic.payloadId) return;
            String channel = Utf8String.read(packet, 32767);
            if (channel.startsWith("ftbquests:") || channel.startsWith("ftbteams:")
                    || channel.startsWith("ftblibrary:")) traffic.ftb.add(size);
            if (channel.startsWith("questweft:")) traffic.questweft.add(size);
        } catch (RuntimeException ex) {
            // Fail the measurement, but always let the real decoder/encoder handle the packet.
            failure = ex;
        }
    }

    static PacketMeter install(ServerPlayer player) {
        Channel channel = player.connection.getConnection().channel();
        PacketMeter meter = new PacketMeter();
        Runnable attach = () -> {
            var pipeline = channel.pipeline();
            var decoder = pipeline.context(PacketDecoder.class);
            var encoder = pipeline.context(PacketEncoder.class);
            if (decoder == null || encoder == null)
                throw new IllegalStateException("Expected TCP PLAY pipeline " + pipeline.names());
            pipeline.addBefore(decoder.name(), "questweft_meter_in", new ChannelInboundHandlerAdapter() {
                @Override public void channelRead(ChannelHandlerContext ctx, Object msg) {
                    meter.observe(meter.in, msg);
                    ctx.fireChannelRead(msg);
                }
            });
            // Outbound pipeline traversal is reversed. Before the encoder in the
            // pipeline list means immediately after it has written the ByteBuf.
            pipeline.addBefore(encoder.name(), "questweft_meter_out", new ChannelOutboundHandlerAdapter() {
                @Override public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                    meter.observe(meter.out, msg);
                    ctx.write(msg, promise);
                }
            });
        };
        if (channel.eventLoop().inEventLoop()) attach.run();
        else channel.eventLoop().submit(attach).syncUninterruptibly();
        return meter;
    }
}
