package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static cc.blynk.integration.TestUtil.notAllowed;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.server.core.protocol.enums.Command.GET_ENERGY;
import static cc.blynk.server.core.protocol.model.messages.MessageFactory.produce;

/**
 * Energy was removed. The original app still asks for the balance and checks widget costs against it
 * before adding them, so the server always reports a large fixed balance and never answers ENERGY_LIMIT.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/2/2015.
 * Modified by Gabriele Lauricella, 2026.
 *
 */
@RunWith(MockitoJUnitRunner.class)
public class EnergyWorkflowTest extends SingleServerInstancePerTest {

    @Test
    public void testGetEnergyIsUnlimited() throws Exception {
        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(1, GET_ENERGY, "1000000"));
    }

    @Test
    public void testNoEnergyLimitWhenCreatingProjectsAndWidgets() throws Exception {
        clientPair.appClient.createDash("{\"id\":2, \"createdAt\":1458856800001, \"name\":\"test board\"}");
        clientPair.appClient.verifyResult(ok(1));

        //the old limit was hit after 10 buttons with this balance
        for (int i = 2; i < 30; i++) {
            clientPair.appClient.createWidget(2, "{\"id\":X, \"width\":1, \"height\":1, \"x\":2, \"y\":2, \"label\":\"Some Text 2\", \"type\":\"BUTTON\", \"pinType\":\"DIGITAL\", \"pin\":2}".replace("X", "" + i));
            clientPair.appClient.verifyResult(ok(i));
        }

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(30, GET_ENERGY, "1000000"));

        clientPair.appClient.deleteDash(2);
        clientPair.appClient.verifyResult(ok(31));

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(32, GET_ENERGY, "1000000"));
    }

    @Test
    public void testAddEnergyAndRedeemAreNotAllowed() throws Exception {
        clientPair.appClient.send("addEnergy 1000" + "\0" + "1370-3990-1414-55681");
        clientPair.appClient.verifyResult(notAllowed(1));

        clientPair.appClient.send("redeem 123");
        clientPair.appClient.verifyResult(notAllowed(2));
    }

}
