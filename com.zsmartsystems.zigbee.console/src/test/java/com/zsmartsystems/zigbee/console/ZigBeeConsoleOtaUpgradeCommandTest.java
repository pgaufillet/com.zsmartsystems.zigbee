/**
 * Copyright (c) 2016-2026 by the respective copyright holders.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 */
package com.zsmartsystems.zigbee.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

import com.zsmartsystems.zigbee.IeeeAddress;
import com.zsmartsystems.zigbee.ZigBeeEndpoint;
import com.zsmartsystems.zigbee.ZigBeeEndpointAddress;
import com.zsmartsystems.zigbee.ZigBeeNetworkManager;
import com.zsmartsystems.zigbee.ZigBeeNode;
import com.zsmartsystems.zigbee.app.otaserver.ZclOtaUpgradeServer;
import com.zsmartsystems.zigbee.app.otaserver.ZigBeeOtaFile;
import com.zsmartsystems.zigbee.app.otaserver.ZigBeeOtaServerStatus;
import com.zsmartsystems.zigbee.zcl.clusters.ZclOtaUpgradeCluster;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ImageNotifyCommand;

/**
 * Tests for {@link ZigBeeConsoleOtaUpgradeCommand}
 */
public class ZigBeeConsoleOtaUpgradeCommandTest {
    private static final int OTA_CLUSTER = ZclOtaUpgradeCluster.CLUSTER_ID;

    private ZigBeeNetworkManager networkManager;
    private ZigBeeEndpoint endpoint1;
    private ZigBeeEndpoint endpoint2;

    @BeforeEach
    public void setup() {
        networkManager = Mockito.mock(ZigBeeNetworkManager.class);

        // All devices use the same endpoint number
        endpoint1 = mockEndpoint(0x1111, "1111111111111111", 0x004B4203);
        endpoint2 = mockEndpoint(0x2222, "2222222222222222", 0x004D45FF);
        Set<ZigBeeNode> nodes = new LinkedHashSet<>(
                Arrays.asList(endpoint2.getParentNode(), endpoint1.getParentNode()));
        Mockito.when(networkManager.getNodes()).thenReturn(nodes);
    }

    @Test
    public void allDevicesAreListed() {
        String output = process("otaupgrade");

        int position1 = output.indexOf("1111/1     1111111111111111");
        int position2 = output.indexOf("2222/1     2222222222222222");
        assertTrue(position1 > 0, output);
        assertTrue(position2 > position1, output);
    }

    @Test
    public void stateOfEachDevice() {
        assertTrue(process("otaupgrade", "state", "4369").contains("004B4203"));
        assertTrue(process("otaupgrade", "state", "8738").contains("004D45FF"));
    }

    @Test
    public void notifyDoesNotWaitForDefaultResponse() {
        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(endpoint1.getOutputCluster(OTA_CLUSTER)).thenReturn(cluster);

        process("otaupgrade", "notify", "4369/1");

        ArgumentCaptor<ImageNotifyCommand> captor = ArgumentCaptor.forClass(ImageNotifyCommand.class);
        Mockito.verify(cluster).sendCommand(captor.capture());
        assertTrue(captor.getValue().isDisableDefaultResponse());
    }

    @Test
    public void absoluteAndRelativeFilenames(@TempDir Path folder) throws Exception {
        Path absolute = folder.resolve("image.zigbee").toAbsolutePath();
        Files.write(absolute, createImage());
        assertTrue(process("otaupgrade", "file", absolute.toString()).contains("OTA File: "));
        process("otaupgrade", "start", "4369/1", absolute.toString());

        Path relative = Paths.get("").toAbsolutePath().relativize(absolute);
        assertTrue(relative.toString().startsWith(".." + File.separator));
        assertTrue(process("otaupgrade", "file", relative.toString()).contains("OTA File: "));
        process("otaupgrade", "start", "4369/1", relative.toString());

        ArgumentCaptor<ZigBeeOtaFile> captor = ArgumentCaptor.forClass(ZigBeeOtaFile.class);
        Mockito.verify((ZclOtaUpgradeServer) endpoint1.getApplication(OTA_CLUSTER), Mockito.times(2))
                .setFirmware(captor.capture());
        assertEquals(Integer.valueOf(0x004D45FF), captor.getAllValues().get(0).getFileVersion());
        assertEquals(Integer.valueOf(0x004D45FF), captor.getAllValues().get(1).getFileVersion());
    }

    private String process(String... args) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        new ZigBeeConsoleOtaUpgradeCommand().process(networkManager, args, new PrintStream(output, true));
        return output.toString();
    }

    private byte[] createImage() {
        ByteBuffer image = ByteBuffer.allocate(60).order(ByteOrder.LITTLE_ENDIAN);
        image.putInt(0x0BEEF11E).putShort((short) 0x0100).putShort((short) 56).putShort((short) 0);
        image.putShort((short) 0x1021).putShort((short) 14).putInt(0x004D45FF).putShort((short) 2);
        image.putInt(52, 60);
        return image.array();
    }

    private ZigBeeEndpoint mockEndpoint(int networkAddress, String ieeeAddress, int fileVersion) {
        ZclOtaUpgradeServer server = Mockito.mock(ZclOtaUpgradeServer.class);
        Mockito.when(server.getServerStatus()).thenReturn(ZigBeeOtaServerStatus.OTA_UNINITIALISED);
        Mockito.when(server.getCurrentFileVersion()).thenReturn(fileVersion);

        ZigBeeNode node = Mockito.mock(ZigBeeNode.class);
        ZigBeeEndpoint endpoint = Mockito.mock(ZigBeeEndpoint.class);
        Mockito.when(endpoint.getEndpointId()).thenReturn(1);
        Mockito.when(endpoint.getEndpointAddress()).thenReturn(new ZigBeeEndpointAddress(networkAddress, 1));
        Mockito.when(endpoint.getIeeeAddress()).thenReturn(new IeeeAddress(ieeeAddress));
        Mockito.when(endpoint.getApplication(OTA_CLUSTER)).thenReturn(server);
        Mockito.when(endpoint.getParentNode()).thenReturn(node);

        Mockito.when(node.getNetworkAddress()).thenReturn(networkAddress);
        Mockito.when(node.getEndpoints()).thenReturn(Collections.singletonList(endpoint));
        Mockito.when(node.getEndpoint(1)).thenReturn(endpoint);
        Mockito.when(networkManager.getNode(ArgumentMatchers.eq(networkAddress))).thenReturn(node);
        return endpoint;
    }
}
