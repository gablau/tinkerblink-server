package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.model.tcp.TestAppClient;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static cc.blynk.integration.TestUtil.notAllowed;

/**
 * Facebook login was removed: the server refuses it.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 28.04.16.
 * Modified by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class FacebookLoginTest extends SingleServerInstancePerTest {

    @Test
    public void facebookLoginIsNotAllowed() throws Exception {
        TestAppClient appClient = new TestAppClient(properties);
        appClient.start();
        appClient.send("login " + getUserName() + "\0" + "someFacebookToken" + "\0" + "Android" + "\0" + "1.10.4"
                + "\0" + "facebook");
        appClient.verifyResult(notAllowed(1));
    }

}
