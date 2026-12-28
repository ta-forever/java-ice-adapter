package org.ice4j.socket;

import org.ice4j.Transport;
import org.ice4j.TransportAddress;
import org.jitsi.utils.logging2.LoggerImpl;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;

/** Covers the changes in our copies of the ice4j classes, see the README.md next to them. */
public class PatchedSocketsTest {

    private static final InetAddress LOOPBACK = InetAddress.getLoopbackAddress();

    @Rule
    public final Timeout timeout = Timeout.seconds(20);

    private static TransportAddress server(String ip) {
        return new TransportAddress(ip, 3478, Transport.UDP);
    }

    private static DatagramPacket packet(int length, DatagramSocket to) {
        return new DatagramPacket(new byte[length], length, LOOPBACK, to.getLocalPort());
    }

    @Test
    public void relaysOfDifferentServersDoNotShareASocket() throws Exception {
        assertEquals(new TurnDatagramPacketFilter(server("192.0.2.1")), new TurnDatagramPacketFilter(server("192.0.2.1")));
        assertNotEquals(new TurnDatagramPacketFilter(server("192.0.2.1")), new TurnDatagramPacketFilter(server("192.0.2.2")));

        try (MultiplexingDatagramSocket socket = new MultiplexingDatagramSocket(0, LOOPBACK)) {
            assertNotSame(socket.getSocket(new TurnDatagramPacketFilter(server("192.0.2.1"))),
                    socket.getSocket(new TurnDatagramPacketFilter(server("192.0.2.2"))));
        }
    }

    @Test
    public void largePacketsAreNotCutOff() throws Exception {
        try (DatagramSocket remote = new DatagramSocket(0, LOOPBACK);
             MultiplexingDatagramSocket local = new MultiplexingDatagramSocket(0, LOOPBACK);
             MergingDatagramSocket merging = new MergingDatagramSocket(new LoggerImpl("test"))) {
            merging.add(local);
            remote.send(packet(2000, local));

            DatagramPacket received = new DatagramPacket(new byte[65536], 65536);
            merging.receive(received);
            assertEquals(2000, received.getLength());
        }
    }

    @Test
    public void discardedPacketDoesNotRedirectSending() throws Exception {
        try (DatagramSocket peer = new DatagramSocket(0, LOOPBACK);
             DatagramSocket stranger = new DatagramSocket(0, LOOPBACK);
             DatagramSocket selected = new DatagramSocket(0, LOOPBACK);
             DatagramSocket other = new DatagramSocket(0, LOOPBACK);
             MergingDatagramSocket merging = new MergingDatagramSocket(new LoggerImpl("test")) {
                 @Override
                 protected boolean accept(DatagramPacket p) {
                     return ((InetSocketAddress) p.getSocketAddress()).getPort() == peer.getLocalPort();
                 }
             }) {
            merging.add(selected);
            merging.add(other);

            peer.send(packet(10, selected));
            merging.receive(new DatagramPacket(new byte[100], 100));

            stranger.send(packet(10, other));
            Thread.sleep(500); // let the reader thread of the other socket handle it

            merging.send(packet(20, peer));
            DatagramPacket reply = new DatagramPacket(new byte[100], 100);
            peer.receive(reply);
            assertEquals(20, reply.getLength());
            assertEquals(selected.getLocalPort(), reply.getPort());
        }
    }
}
