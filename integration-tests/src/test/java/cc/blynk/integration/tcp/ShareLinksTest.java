package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.model.tcp.TestAppClient;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.model.auth.ShareLink;
import cc.blynk.utils.AppNameUtil;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static cc.blynk.integration.TestUtil.appSync;
import static cc.blynk.integration.TestUtil.hardware;
import static cc.blynk.integration.TestUtil.notAllowed;
import static cc.blynk.integration.TestUtil.ok;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Personal share links (ShareLink): the app logs in with SHARE_LOGIN as with the project share token.
 * The owner is the client pair of the test (project 1, device 0 connected, project sharing off).
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class ShareLinksTest extends SingleServerInstancePerTest {

    private TestAppClient linkApp;

    @After
    public void cleanLinks() {
        if (linkApp != null) {
            linkApp.stop();
        }
        holder.shareLinks.removeOwner(getUserName());
    }

    private String addLink(boolean control) {
        String token = "link" + Integer.toHexString(getUserName().hashCode()) + (control ? "c" : "v");
        holder.shareLinks.add(new ShareLink(token, getUserName(), 1, "Mamma", control, System.currentTimeMillis()));
        return token;
    }

    private void login(String token) throws Exception {
        linkApp = new TestAppClient(properties);
        linkApp.start();
        linkApp.send("shareLogin " + getUserName() + " " + token + " Android 24");
    }

    @Test
    public void linkWorksWithTheProjectSharingOff() throws Exception {
        clientPair.appClient.send("sharing 1 off");
        clientPair.appClient.verifyResult(ok(1));
        assertFalse(holder.userDao.getByName(getUserName(), AppNameUtil.BLYNK).profile.getDashById(1).isShared);
        login(addLink(true));
        linkApp.verifyResult(ok(1));

        linkApp.send("loadProfileGzipped");
        Profile profile = linkApp.parseProfile(2);
        assertEquals(1, profile.dashBoards.length);
        assertEquals(1, profile.dashBoards[0].id);
        assertFalse(linkApp.getBody(2).contains("\"token\""));

        //link -> device and owner's app
        linkApp.send("hardware 1-0 vw 77 1");
        clientPair.hardwareClient.verifyResult(hardware(3, "vw 77 1"));
        clientPair.appClient.verifyResult(appSync(3, "1-0 vw 77 1"));

        //owner's app -> link
        clientPair.appClient.send("hardware 1-0 vw 79 7");
        linkApp.verifyResult(appSync(2, "1-0 vw 79 7"));

        //device -> link
        clientPair.hardwareClient.send("hardware vw 78 5");
        linkApp.verifyResult(hardware(1, "1-0 vw 78 5"));
    }

    @Test
    public void viewOnlyLinkCannotCommand() throws Exception {
        login(addLink(false));
        linkApp.verifyResult(ok(1));
        linkApp.send("hardware 1-0 vw 77 1");
        linkApp.verifyResult(notAllowed(2));
        clientPair.hardwareClient.never(hardware(2, "vw 77 1"));

        clientPair.hardwareClient.send("hardware vw 78 5");
        linkApp.verifyResult(hardware(1, "1-0 vw 78 5"));
    }

    @Test
    public void linkNeedsTheOwnerEmail() throws Exception {
        String token = addLink(true);
        linkApp = new TestAppClient(properties);
        linkApp.start();
        linkApp.send("shareLogin someone@else.com " + token + " Android 24");
        linkApp.verifyResult(notAllowed(1));
    }

    @Test
    public void revokedLinkDisconnectsAndNoLongerWorks() throws Exception {
        String token = addLink(true);
        login(token);
        linkApp.verifyResult(ok(1));

        holder.shareLinks.remove(token);
        holder.sessionDao.userSession.get(new UserKey(getUserName(), AppNameUtil.BLYNK)).closeSharedAccess(token);
        for (int i = 0; i < 100 && !linkApp.isClosed(); i++) {
            Thread.sleep(50);
        }
        assertTrue(linkApp.isClosed());
        //the owner's app stays connected
        assertFalse(clientPair.appClient.isClosed());

        login(token);
        linkApp.verifyResult(notAllowed(1));
    }

}
