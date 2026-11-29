package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.server.core.model.DashBoard;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static cc.blynk.integration.TestUtil.notAllowed;
import static cc.blynk.integration.TestUtil.ok;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Commands of features removed from the server (published apps): the original app still sends them,
 * so they get NOT_ALLOWED and the connection keeps working.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class RemovedFeaturesTest extends SingleServerInstancePerTest {

    @Test
    public void commandsOfPublishedAppsAreRefusedAndTheConnectionStaysOpen() throws Exception {
        String[] commands = {
                "createApp {\"id\":1,\"name\":\"My app\"}",
                "updateApp {\"id\":1,\"name\":\"My app\"}",
                "deleteApp 1",
                "updateFace 1",
                "emailQr 1\0" + "1",
                "getProjectByToken 0123456789abcdef",
                "assignToken 1\0" + "0123456789abcdef",
                //the preview of a published app
                "loadProfileGzipped 1\0" + "0123456789abcdef\0" + "1",
        };
        int id = 0;
        for (String command : commands) {
            clientPair.appClient.send(command);
            clientPair.appClient.verifyResult(notAllowed(++id));
        }

        clientPair.appClient.send("ping");
        clientPair.appClient.verifyResult(ok(++id));

        //the projects of the user are untouched
        DashBoard dash = holder.userDao.getByName(getUserName(), "Blynk").profile.getDashById(1);
        assertNotNull(dash);
        assertEquals(1, holder.userDao.getByName(getUserName(), "Blynk").profile.dashBoards.length);
    }

}
