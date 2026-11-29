package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.model.tcp.TestAppClient;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.ShareLink;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Projects of a user assigned to another one (ProjectAssignment): the viewer's app sees them as its own,
 * gets the updates of their devices and, with control, sends commands; it never edits them.
 * The owner is the client pair of the test (project 1, device 0 connected).
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class AssignedProjectsTest extends SingleServerInstancePerTest {

    private TestAppClient viewerApp;
    private String viewer;

    @After
    public void cleanAssignments() {
        if (viewerApp != null) {
            viewerApp.stop();
        }
        holder.projectAssignments.removeUser(getUserName());
    }

    private void loginViewer(boolean control) throws Exception {
        viewer = "viewer-" + getUserName();
        holder.userDao.add(viewer, SHA256Util.makeHash("1", viewer), AppNameUtil.BLYNK);
        holder.projectAssignments.put(new ProjectAssignment(viewer, getUserName(), 1, control));
        viewerApp = new TestAppClient(properties);
        viewerApp.start();
        viewerApp.login(viewer, "1", "Android", "2.27.34");
        viewerApp.verifyResult(ok(1));
        viewerApp.reset();
    }

    @Test
    public void profileHasTheAssignedProjectWithoutTokens() throws Exception {
        loginViewer(false);
        viewerApp.send("loadProfileGzipped");
        String body = viewerApp.getBody();
        assertTrue(body.contains("\"assigned\":{\"owner\":\"" + getUserName() + "\",\"control\":false}"));
        assertFalse(body.contains("\"token\""));

        viewerApp.reset();
        viewerApp.send("loadProfileGzipped");
        Profile profile = viewerApp.parseProfile(1);
        assertEquals(1, profile.dashBoards.length);
        DashBoard dash = profile.dashBoards[0];
        assertEquals(1, dash.id);
        assertNull(dash.devices[0].token);

        viewerApp.reset();
        viewerApp.send("loadProfileGzipped 1");
        assertTrue(viewerApp.getBody().contains("\"assigned\""));
    }

    @Test
    public void controlSendsCommandsAndGetsUpdates() throws Exception {
        loginViewer(true);
        viewerApp.activate(1);
        viewerApp.verifyResult(ok(1));

        //viewer -> device, and the owner's app sees it
        viewerApp.send("hardware 1-0 vw 77 100");
        clientPair.hardwareClient.verifyResult(hardware(2, "vw 77 100"));
        clientPair.appClient.verifyResult(appSync(2, "1-0 vw 77 100"));

        //device -> owner's app and viewer
        clientPair.hardwareClient.send("hardware vw 78 5");
        clientPair.appClient.verifyResult(hardware(1, "1-0 vw 78 5"));
        viewerApp.verifyResult(hardware(1, "1-0 vw 78 5"));

        //owner's app -> device and viewer
        clientPair.appClient.send("hardware 1-0 vw 79 7");
        clientPair.hardwareClient.verifyResult(hardware(1, "vw 79 7"));
        viewerApp.verifyResult(appSync(1, "1-0 vw 79 7"));
    }

    @Test
    public void viewOnlyGetsUpdatesButCannotCommand() throws Exception {
        loginViewer(false);
        viewerApp.activate(1);
        viewerApp.verifyResult(ok(1));

        viewerApp.send("hardware 1-0 vw 77 100");
        viewerApp.verifyResult(notAllowed(2));
        clientPair.hardwareClient.never(hardware(2, "vw 77 100"));

        clientPair.hardwareClient.send("hardware vw 78 5");
        viewerApp.verifyResult(hardware(1, "1-0 vw 78 5"));
    }

    @Test
    public void projectEditsAndHistoryDeletionAreRefused() throws Exception {
        loginViewer(true);
        viewerApp.send("updateDash {\"id\":1,\"name\":\"renamed\"}");
        viewerApp.verifyResult(notAllowed(1));
        viewerApp.send("deleteDash 1");
        viewerApp.verifyResult(notAllowed(2));
        viewerApp.send("deleteDeviceData 1-0");
        viewerApp.verifyResult(notAllowed(3));
        viewerApp.send("getShareToken 1");
        viewerApp.verifyResult(notAllowed(4));
        viewerApp.send("refreshToken 1\0" + "0");
        viewerApp.verifyResult(notAllowed(5));
        //sent by the app at login for the projects with a Notification widget: accepted, nothing stored
        viewerApp.send("addPushToken 1\0uid\0token");
        viewerApp.verifyResult(ok(6));
        assertEquals("My Dashboard", holder.userDao.getByName(getUserName(), AppNameUtil.BLYNK)
                .profile.getDashById(1).name);
    }

    @Test
    public void viewerOwnProjectsWorkAsBefore() throws Exception {
        loginViewer(true);
        viewerApp.createDash("{\"id\":5,\"name\":\"own\"}");
        viewerApp.verifyResult(ok(1));
        viewerApp.send("updateDash {\"id\":5,\"name\":\"own renamed\"}");
        viewerApp.verifyResult(ok(2));
        //an id already used by an assigned project cannot be created
        viewerApp.createDash("{\"id\":1,\"name\":\"clash\"}");
        viewerApp.verifyResult(notAllowed(3));
    }

    //the same rules for the shared access (QR of the app): no device tokens, no history deletion
    @Test
    public void sharedAccessGetsNoTokensAndCannotDeleteHistory() throws Exception {
        clientPair.appClient.send("sharing 1 on");
        clientPair.appClient.verifyResult(ok(1));
        clientPair.appClient.send("getShareToken 1");
        String sharedToken = clientPair.appClient.getBody(2);

        TestAppClient sharedApp = new TestAppClient(properties);
        sharedApp.start();
        try {
            sharedApp.send("shareLogin " + getUserName() + " " + sharedToken + " Android 24");
            sharedApp.verifyResult(ok(1));
            sharedApp.send("getDevices 1");
            String devices = sharedApp.getBody(2);
            assertTrue(devices.contains("\"id\":0"));
            assertFalse(devices.contains("\"token\""));
            sharedApp.send("deleteDeviceData 1-0");
            sharedApp.verifyResult(notAllowed(3));
        } finally {
            sharedApp.stop();
        }
    }

    @Test
    public void unassignedProjectsAreNotSent() throws Exception {
        loginViewer(true);
        clientPair.appClient.createDash("{\"id\":2,\"name\":\"private\"}");
        clientPair.appClient.verifyResult(ok(1));
        clientPair.appClient.deactivate(1);
        clientPair.appClient.verifyResult(ok(2));
        viewerApp.neverAfter(300, appSync(2, ""));

        viewerApp.send("loadProfileGzipped");
        Profile profile = viewerApp.parseProfile(1);
        assertEquals(1, profile.dashBoards.length);
    }

    //every command on the project that is not a read, a sync or (with control) a widget command: refused
    //even with control, before its body is read, and the owner's project does not change
    @Test
    public void everyChangeOfTheProjectIsRefusedEvenWithControl() throws Exception {
        String before = ownerDash().toString();
        loginViewer(true);
        String[] commands = {
            "createDash {\"id\":1,\"name\":\"mine\"}", "updateDash {\"id\":1,\"name\":\"renamed\"}",
            "deleteDash 1", "deleteEnhancedData 1", "export 1", "deleteDeviceData 1-0",
            "createWidget 1", "updateWidget 1", "deleteWidget 1",
            "createTemplate 1", "updateTemplate 1", "deleteTemplate 1", "updateSettings 1",
            "createDevice 1", "updateDevice 1", "deleteDevice 1", "getDevice 1",
            "createTag 1", "updateTag 1", "deleteTag 1", "getTags 1",
            "refreshToken 1", "sharing 1 off", "getShareToken 1", "refreshShareToken 1", "getCloneCode 1",
            "setProperty 1 4 label x", "hardwarebt 1 vw 1 1", "getProvisionToken 1", "email 1",
            "createReport 1", "updateReport 1", "deleteReport 1", "exportReport 1"
        };
        for (int i = 0; i < commands.length; i++) {
            viewerApp.send(commands[i]);
            viewerApp.verifyResult(notAllowed(i + 1));
        }
        //the connection stays open
        viewerApp.send("ping");
        viewerApp.verifyResult(ok(commands.length + 1));
        assertEquals(before, ownerDash().toString());
        assertEquals(1, holder.projectAssignments.getAll().stream()
                .filter(a -> a.viewer.equals(viewer)).count());
    }

    private DashBoard ownerDash() {
        return holder.userDao.getByName(getUserName(), AppNameUtil.BLYNK).profile.getDashById(1);
    }

    //the viewer reads the owner's project: a change shows at the next load, without new assignments
    @Test
    public void changesOfTheOwnerShowAtTheNextLoad() throws Exception {
        loginViewer(false);
        clientPair.appClient.send("updateDash {\"id\":1,\"name\":\"Garden\"}");
        clientPair.appClient.verifyResult(ok(1));

        viewerApp.send("loadProfileGzipped");
        Profile profile = viewerApp.parseProfile(1);
        assertEquals("Garden", profile.dashBoards[0].name);
    }

    //deleting the project from the app ends its assignments and its personal links: the apps that use
    //them are disconnected, and reconnect without the project
    @Test
    public void deletingTheProjectEndsAssignmentsAndLinks() throws Exception {
        loginViewer(true);
        String token = "link" + Integer.toHexString(getUserName().hashCode()) + "d";
        holder.shareLinks.add(new ShareLink(token, getUserName(), 1, "Mamma", true, System.currentTimeMillis()));
        TestAppClient linkApp = new TestAppClient(properties);
        linkApp.start();
        linkApp.send("shareLogin " + getUserName() + " " + token + " Android 24");
        linkApp.verifyResult(ok(1));

        clientPair.appClient.send("deleteDash 1");
        clientPair.appClient.verifyResult(ok(1));

        waitClosed(viewerApp);
        waitClosed(linkApp);
        assertTrue(holder.projectAssignments.getAll().stream().noneMatch(a -> a.viewer.equals(viewer)));
        assertNull(holder.shareLinks.getByToken(token));

        viewerApp = new TestAppClient(properties);
        viewerApp.start();
        viewerApp.login(viewer, "1", "Android", "2.27.34");
        viewerApp.verifyResult(ok(1));
        viewerApp.reset();
        viewerApp.send("loadProfileGzipped");
        assertEquals(0, viewerApp.parseProfile(1).dashBoards.length);

        linkApp = new TestAppClient(properties);
        linkApp.start();
        linkApp.send("shareLogin " + getUserName() + " " + token + " Android 24");
        linkApp.verifyResult(notAllowed(1));
        linkApp.stop();
    }

    private static void waitClosed(TestAppClient client) throws InterruptedException {
        for (int i = 0; i < 100 && !client.isClosed(); i++) {
            Thread.sleep(50);
        }
        assertTrue("the connection is still open", client.isClosed());
    }

}
