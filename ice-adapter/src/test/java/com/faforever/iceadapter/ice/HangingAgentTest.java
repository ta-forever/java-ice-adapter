package com.faforever.iceadapter.ice;

import com.faforever.iceadapter.IceAdapter;
import com.faforever.iceadapter.debug.Debug;
import org.ice4j.ice.Agent;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** An ICE agent that never finishes closing must not take the rest of the adapter down with it. */
public class HangingAgentTest {

    @Rule
    public final Timeout timeout = Timeout.seconds(10);

    private final CountDownLatch freeCalled = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private GameSession session;

    @Before
    public void setUp() throws Exception {
        Debug.init();
        session = new GameSession();
        IceAdapter.gameSession = session;
        session.connectToPeer("hanging", 1, false);
        session.connectToPeer("other", 2, false);

        Field agent = PeerIceModule.class.getDeclaredField("agent");
        agent.setAccessible(true);
        agent.set(session.getPeers().get(1).getIce(), new Agent() {
            @Override
            public void free() {
                freeCalled.countDown();
                try {
                    release.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
    }

    @After
    public void tearDown() {
        release.countDown();
        IceAdapter.gameSession = null;
    }

    @Test
    public void disconnectingReturnsAndOtherPeersStayUsable() throws Exception {
        session.disconnectFromPeer(1);
        assertTrue("agent must still be freed", freeCalled.await(2, TimeUnit.SECONDS));
        assertFalse(session.getPeers().containsKey(1));

        session.connectToPeer("hanging", 1, false);
        session.disconnectFromPeer(2);
        assertFalse(session.getPeers().containsKey(2));
    }

    @Test
    public void gameShutdownClosesAllPeers() throws Exception {
        Peer other = session.getPeers().get(2);

        IceAdapter.onFAShutdown();

        assertTrue("agent must still be freed", freeCalled.await(2, TimeUnit.SECONDS));
        assertTrue(other.isClosing());
    }
}
