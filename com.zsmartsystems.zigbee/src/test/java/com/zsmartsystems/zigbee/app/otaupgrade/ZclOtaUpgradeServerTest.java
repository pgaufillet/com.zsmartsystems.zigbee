/**
 * Copyright (c) 2016-2026 by the respective copyright holders.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v1.0
 * which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v10.html
 */
package com.zsmartsystems.zigbee.app.otaupgrade;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import com.zsmartsystems.zigbee.CommandResult;
import com.zsmartsystems.zigbee.IeeeAddress;
import com.zsmartsystems.zigbee.TestUtilities;
import com.zsmartsystems.zigbee.ZigBeeCommand;
import com.zsmartsystems.zigbee.ZigBeeEndpoint;
import com.zsmartsystems.zigbee.ZigBeeEndpointAddress;
import com.zsmartsystems.zigbee.ZigBeeNetworkManager;
import com.zsmartsystems.zigbee.ZigBeeNode;
import com.zsmartsystems.zigbee.ZigBeeStatus;
import com.zsmartsystems.zigbee.app.otaserver.ImageUpgradeStatus;
import com.zsmartsystems.zigbee.app.otaserver.ZclOtaUpgradeServer;
import com.zsmartsystems.zigbee.app.otaserver.ZigBeeOtaFile;
import com.zsmartsystems.zigbee.app.otaserver.ZigBeeOtaServerStatus;
import com.zsmartsystems.zigbee.app.otaserver.ZigBeeOtaStatusCallback;
import com.zsmartsystems.zigbee.internal.NotificationService;
import com.zsmartsystems.zigbee.zcl.ZclAttribute;
import com.zsmartsystems.zigbee.zcl.ZclStatus;
import com.zsmartsystems.zigbee.zcl.clusters.ZclOtaUpgradeCluster;
import com.zsmartsystems.zigbee.zcl.clusters.general.ReadAttributesCommand;
import com.zsmartsystems.zigbee.zcl.clusters.general.ReadAttributesResponse;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ImageBlockCommand;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ImageBlockResponse;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ImageNotifyCommand;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ImagePageCommand;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.QueryNextImageCommand;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.QueryNextImageResponse;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.UpgradeEndCommand;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.UpgradeEndResponse;
import com.zsmartsystems.zigbee.zcl.clusters.otaupgrade.ZclOtaUpgradeCommand;
import com.zsmartsystems.zigbee.zcl.field.ByteArray;
import com.zsmartsystems.zigbee.zcl.field.ReadAttributeStatusRecord;
import com.zsmartsystems.zigbee.zdo.field.NodeDescriptor;

/**
 *
 * @author Chris Jackson
 *
 */
public class ZclOtaUpgradeServerTest implements ZigBeeOtaStatusCallback {
    private List<ZigBeeOtaServerStatus> otaStatusCapture;

    @Test
    public void testNotify() throws Exception {
        ArgumentCaptor<ZigBeeCommand> mockedCommandCaptor = ArgumentCaptor.forClass(ZigBeeCommand.class);

        NodeDescriptor nodeDescriptor = new NodeDescriptor();
        IeeeAddress ieeeAddress = new IeeeAddress("1234567890ABCDEF");
        ZigBeeEndpointAddress networkAddress = new ZigBeeEndpointAddress(1234, 56);
        ZigBeeNetworkManager mockedNetworkManager = Mockito.mock(ZigBeeNetworkManager.class);
        ZigBeeNode node = new ZigBeeNode(mockedNetworkManager, ieeeAddress);
        node.setNetworkAddress(networkAddress.getAddress());
        node.setNodeDescriptor(nodeDescriptor);
        ZigBeeEndpoint endpoint = new ZigBeeEndpoint(node, networkAddress.getEndpoint());
        // device.setIeeeAddress(ieeeAddress);
        List<Integer> outClusters = new ArrayList<Integer>();
        outClusters.add(ZclOtaUpgradeCluster.CLUSTER_ID);
        endpoint.setOutputClusterIds(outClusters);
        ZigBeeOtaStatusCallback mockedCallback = Mockito.mock(ZigBeeOtaStatusCallback.class);
        otaStatusCapture = new ArrayList<ZigBeeOtaServerStatus>();

        Set<ZigBeeEndpoint> devices = new HashSet<ZigBeeEndpoint>();
        devices.add(endpoint);

        Mockito.when(mockedNetworkManager.getNode((IeeeAddress) ArgumentMatchers.any())).thenReturn(node);
        // Mockito.when(mockedNetworkManager.getDevice((ZigBeeAddress) Matchers.anyObject())).thenReturn(endpoint);
        // Mockito.when(mockedNetworkManager.getNodeDevices((IeeeAddress) Matchers.anyObject())).thenReturn(devices);

        // ZigBeeTransportTransmit mockedTransport = Mockito.mock(ZigBeeTransportTransmit.class);
        // ArgumentCaptor<ZigBeeApsFrame> mockedApsFrameListener = ArgumentCaptor.forClass(ZigBeeApsFrame.class);

        // try {
        // Mockito.doNothing().when(mockedTransport).sendCommand(mockedApsFrameListener.capture());
        // } catch (ZigBeeException e) {
        // e.printStackTrace();
        // }

        Mockito.doAnswer(new Answer<Integer>() {
            @Override
            public Integer answer(InvocationOnMock invocation) {
                return 0;
            }
        }).when(mockedNetworkManager).sendCommand(mockedCommandCaptor.capture());

        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(cluster.getNotificationService()).thenReturn(new NotificationService());

        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        assertEquals(ZigBeeStatus.SUCCESS, server.appStartup(cluster));
        Mockito.verify(cluster, Mockito.times(1)).addCommandListener(server);
        server.addListener(this);
        server.addListener(this);

        ZigBeeOtaFile otaFile = Mockito.mock(ZigBeeOtaFile.class);

        // Set the firmware and send notification
        server.setFirmware(otaFile);
        Mockito.verify(cluster, Mockito.times(1)).sendCommand(ArgumentMatchers.any(ImageNotifyCommand.class));

        Awaitility.await().atMost(1000, TimeUnit.MILLISECONDS).until(() -> otaStatusCapture.size() > 0);

        assertEquals(1, otaStatusCapture.size());
        ZigBeeOtaServerStatus status = otaStatusCapture.get(0);
        assertEquals(ZigBeeOtaServerStatus.OTA_WAITING, status);

        server.removeListener(this);

        server.appShutdown();
        Mockito.verify(cluster, Mockito.times(1)).removeCommandListener(server);

        System.out.println(server.toString());
    }

    @Test
    public void getCurrentFileVersion() {
        ZclAttribute attribute = Mockito.mock(ZclAttribute.class);
        Mockito.when(attribute.readValue(ArgumentMatchers.anyLong())).thenReturn(1234);
        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(cluster.getAttribute(ZclOtaUpgradeCluster.ATTR_CURRENTFILEVERSION)).thenReturn(attribute);

        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.appStartup(cluster);
        assertEquals(Integer.valueOf(1234), server.getCurrentFileVersion());
    }

    @Test
    public void cancelUpgrade() throws Exception {
        otaStatusCapture = new ArrayList<ZigBeeOtaServerStatus>();

        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(cluster.getNotificationService()).thenReturn(new NotificationService());
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        assertEquals(ZigBeeStatus.SUCCESS, server.appStartup(cluster));
        server.addListener(this);
        server.setDataSize(30);
        server.setAutoUpgrade(false);
        server.setAllowExistingFile(true);
        server.setTransferTimeoutPeriod(Integer.MAX_VALUE);

        server.cancelUpgrade();
        await().atMost(1, SECONDS).until(() -> otaStatusCapture.size() == 0);
        assertEquals(0, otaStatusCapture.size());

        ZigBeeOtaFile otaFile = Mockito.mock(ZigBeeOtaFile.class);
        Mockito.when(otaFile.getManufacturerCode()).thenReturn(123);
        Mockito.when(otaFile.getImageType()).thenReturn(987);

        server.setFirmware(otaFile);
        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));
        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));

        QueryNextImageCommand query = new QueryNextImageCommand(0, 123, 987, 0, 0);
        query.setApsSecurity(true);

        server.commandReceived(query);
        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_STARTED));
        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_STARTED));

        otaStatusCapture.clear();
        server.cancelUpgrade();
        await().atMost(1, SECONDS).until(() -> otaStatusCapture.size() > 0);

        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_CANCELLED));

        assertEquals(ZigBeeOtaServerStatus.OTA_CANCELLED, server.getServerStatus());
    }

    @Test
    public void queryNextImageCommand() {
        otaStatusCapture = new ArrayList<ZigBeeOtaServerStatus>();

        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(cluster.getNotificationService()).thenReturn(new NotificationService());
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        assertEquals(ZigBeeStatus.SUCCESS, server.appStartup(cluster));

        ZigBeeOtaStatusCallback callback1 = Mockito.mock(ZigBeeOtaStatusCallback.class);
        Mockito.when(callback1.otaIncomingRequest(ArgumentMatchers.any())).thenReturn(null);
        ZigBeeOtaStatusCallback callback2 = Mockito.mock(ZigBeeOtaStatusCallback.class);
        ZigBeeOtaFile file2 = Mockito.mock(ZigBeeOtaFile.class);
        Mockito.when(callback2.otaIncomingRequest(ArgumentMatchers.any()))
                .thenReturn(file2);

        ZigBeeOtaStatusCallback callback3 = Mockito.mock(ZigBeeOtaStatusCallback.class);
        ZigBeeOtaFile file3 = Mockito.mock(ZigBeeOtaFile.class);
        Mockito.when(callback3.otaIncomingRequest(ArgumentMatchers.any()))
                .thenReturn(file3);

        server.addListener(this);
        server.addListener(callback1);
        server.setDataSize(30);
        server.setAutoUpgrade(false);
        server.setAllowExistingFile(true);
        server.setTransferTimeoutPeriod(Integer.MAX_VALUE);

        QueryNextImageCommand query = new QueryNextImageCommand(0, 123, 987, 0, 0);
        query.setApsSecurity(true);
        server.commandReceived(query);
        Mockito.verify(callback1, Mockito.times(1)).otaIncomingRequest(query);

        server.addListener(callback2);

        server.commandReceived(query);
        Mockito.verify(callback1, Mockito.times(2)).otaIncomingRequest(query);
        Mockito.verify(callback2, Mockito.times(1)).otaIncomingRequest(query);

        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));
        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));

        server.addListener(callback2);

        server.commandReceived(query);
        Mockito.verify(callback1, Mockito.times(2)).otaIncomingRequest(query);
        Mockito.verify(callback2, Mockito.times(1)).otaIncomingRequest(query);

        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));
        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));

        // Transfer is now in progress so we shouldn't notify the listener this time
        server.commandReceived(query);
        Mockito.verify(callback1, Mockito.times(2)).otaIncomingRequest(query);
        Mockito.verify(callback2, Mockito.times(1)).otaIncomingRequest(query);

        server.cancelUpgrade();
        server.addListener(callback3);

        server.commandReceived(query);
        Mockito.verify(callback1, Mockito.times(3)).otaIncomingRequest(query);
        Mockito.verify(callback2, Mockito.times(2)).otaIncomingRequest(query);
        Mockito.verify(callback3, Mockito.times(1)).otaIncomingRequest(query);

        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));
        assertTrue(otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_WAITING));
    }

    @Test
    public void getClusterId() {
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        // Use static number for independent check of cluster ID!
        assertEquals(25, server.getClusterId());
    }

    @Test
    public void completeUpgrade() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.setAutoUpgrade(false);

        // The client has not confirmed the download
        assertFalse(server.completeUpgrade());

        UpgradeEndCommand command = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42);
        server.commandReceived(command);
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_COMPLETE, server.getServerStatus());
        Mockito.verify(cluster).sendDefaultResponse(command, ZclStatus.SUCCESS);

        // The client repeats its request, but the user has not completed the upgrade
        server.commandReceived(command);
        Mockito.verify(cluster, Mockito.times(2)).sendDefaultResponse(command, ZclStatus.SUCCESS);
        verifyNeverApplied(cluster);

        // The client is told only once to apply the image, unless it repeats its request
        assertTrue(server.completeUpgrade());
        assertFalse(server.completeUpgrade());
        ArgumentCaptor<UpgradeEndResponse> captor = ArgumentCaptor.forClass(UpgradeEndResponse.class);
        Mockito.verify(cluster, timeout(1000)).sendCommand(captor.capture());
        assertEquals(Integer.valueOf(123), captor.getValue().getManufacturerCode());
        assertEquals(Integer.valueOf(987), captor.getValue().getImageType());
        assertEquals(Integer.valueOf(42), captor.getValue().getFileVersion());

        await().atMost(5, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_UPGRADE_COMPLETE);
        assertFalse(server.completeUpgrade());
        server.commandReceived(command);
        Mockito.verify(cluster, Mockito.times(1)).sendCommand(ArgumentMatchers.any(UpgradeEndResponse.class));
        Mockito.verify(cluster, Mockito.times(1)).sendResponse(ArgumentMatchers.same(command),
                ArgumentMatchers.any(UpgradeEndResponse.class));
    }

    @Test
    public void completeUpgradeRequiresConfirmedDownload() throws Exception {
        UpgradeEndCommand success = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42);
        ZclOtaUpgradeCluster cluster = mockCluster();

        // A command can't be used to force the upgrade while the transfer is in progress
        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.setAutoUpgrade(false);
        assertFalse(server.completeUpgrade(success));

        // The client rejects its image after it reported a successful download
        server.commandReceived(success);
        server.commandReceived(new UpgradeEndCommand(ZclStatus.INVALID_IMAGE, 123, 987, 42));
        assertEquals(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED, server.getServerStatus());
        assertFalse(server.completeUpgrade());

        // The client requests the image again after it reported a successful download
        server = startTransfer(cluster);
        server.setAutoUpgrade(false);
        server.commandReceived(success);
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));
        assertFalse(server.completeUpgrade());

        // Another file was set, or the upgrade was cancelled, after the client reported a successful download
        server = startTransfer(cluster);
        server.setAutoUpgrade(false);
        server.commandReceived(success);
        server.setFirmware(mockOtaFile(123, 43));
        assertFalse(server.completeUpgrade());

        server = startTransfer(cluster);
        server.setAutoUpgrade(false);
        server.commandReceived(success);
        server.cancelUpgrade();
        assertFalse(server.completeUpgrade());

        Thread.sleep(200);
        verifyNeverApplied(cluster);
    }

    @Test
    public void repeatedUpgradeEndIsAnsweredAgain() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);

        // The client repeats its request before, and after the server has read the new version. The first requests are
        // handled at the same time, and wait for each other in the middle of the processing if this is possible.
        CyclicBarrier barrier = new CyclicBarrier(2);
        UpgradeEndCommand command = Mockito.spy(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42));
        Mockito.doAnswer(invocation -> {
            try {
                barrier.await(200, TimeUnit.MILLISECONDS);
            } catch (TimeoutException | BrokenBarrierException e) {
                // The requests are not handled at the same time
            }
            return 123;
        }).when(command).getManufacturerCode();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        executor.execute(() -> server.commandReceived(command));
        executor.execute(() -> server.commandReceived(command));
        executor.shutdown();
        assertTrue(executor.awaitTermination(5, SECONDS));
        await().atMost(5, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_UPGRADE_COMPLETE);
        server.commandReceived(command);

        // Each request is answered by an UpgradeEndResponse only
        ArgumentCaptor<UpgradeEndResponse> captor = ArgumentCaptor.forClass(UpgradeEndResponse.class);
        Mockito.verify(cluster, Mockito.times(3)).sendResponse(ArgumentMatchers.same(command), captor.capture());
        for (UpgradeEndResponse response : captor.getAllValues()) {
            assertEquals(Integer.valueOf(123), response.getManufacturerCode());
            assertEquals(Integer.valueOf(987), response.getImageType());
            assertEquals(Integer.valueOf(42), response.getFileVersion());
            assertTrue(response.isDisableDefaultResponse());
        }
        Mockito.verify(cluster, never()).sendDefaultResponse(ArgumentMatchers.any(), ArgumentMatchers.any());
        Mockito.verify(cluster, never()).getAttribute(ZclOtaUpgradeCluster.ATTR_IMAGEUPGRADESTATUS);

        // The upgrade is completed only once
        await().during(2, SECONDS).atMost(3, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_UPGRADE_COMPLETE);
        Mockito.verify(cluster, Mockito.times(1)).sendCommand(ArgumentMatchers.any(ReadAttributesCommand.class));
        for (ZigBeeOtaServerStatus status : new ZigBeeOtaServerStatus[] { ZigBeeOtaServerStatus.OTA_TRANSFER_COMPLETE,
                ZigBeeOtaServerStatus.OTA_UPGRADE_FIRMWARE_RESTARTING, ZigBeeOtaServerStatus.OTA_UPGRADE_COMPLETE }) {
            assertEquals(1, Collections.frequency(otaStatusCapture, status));
        }
    }

    @Test
    public void repeatedUpgradeEndIsAnsweredAfterFailure() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.setFirmware(mockOtaFile(123, 43));
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));

        // The client has not received the response, so it still runs its previous version
        UpgradeEndCommand command = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 43);
        server.commandReceived(command);
        await().atMost(5, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED));
        int statusCount = otaStatusCapture.size();

        server.commandReceived(command);
        Mockito.verify(cluster, Mockito.times(2)).sendResponse(ArgumentMatchers.same(command),
                ArgumentMatchers.any(UpgradeEndResponse.class));
        Thread.sleep(200);
        assertEquals(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED, server.getServerStatus());
        assertEquals(statusCount, otaStatusCapture.size());
    }

    @Test
    public void repeatedUpgradeEndIsNotAnsweredOnceImageIsDiscarded() throws Exception {
        UpgradeEndCommand success = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42);
        List<Consumer<ZclOtaUpgradeServer>> events = Arrays.asList(
                server -> server.commandReceived(new UpgradeEndCommand(ZclStatus.INVALID_IMAGE, 123, 987, 42)),
                server -> server.commandReceived(new UpgradeEndCommand(ZclStatus.ABORT, 123, 987, 42)),
                server -> server.commandReceived(new UpgradeEndCommand(ZclStatus.REQUIRE_MORE_IMAGE, 123, 987, 42)),
                server -> server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0)),
                server -> server.setFirmware(mockOtaFile(123, 42)),
                server -> server.cancelUpgrade());
        for (Consumer<ZclOtaUpgradeServer> event : events) {
            ZclOtaUpgradeCluster cluster = mockCluster();
            ZclOtaUpgradeServer server = startTransfer(cluster);
            server.commandReceived(success);
            Mockito.verify(cluster, timeout(1000)).sendResponse(ArgumentMatchers.any(UpgradeEndCommand.class),
                    ArgumentMatchers.any(UpgradeEndResponse.class));

            // The client reports another image
            server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 43));
            server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 986, 42));
            server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 124, 987, 42));

            event.accept(server);
            server.commandReceived(success);
            assertFalse(server.completeUpgrade());

            Thread.sleep(100);
            Mockito.verify(cluster, Mockito.times(1)).sendResponse(ArgumentMatchers.any(UpgradeEndCommand.class),
                    ArgumentMatchers.any(UpgradeEndResponse.class));
            Mockito.verify(cluster, never()).sendCommand(ArgumentMatchers.any(UpgradeEndResponse.class));
        }
    }

    @Test
    public void upgradeEndWithoutTransferIsNeverApplied() throws Exception {
        UpgradeEndCommand command = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42);
        ZclOtaUpgradeCluster cluster = mockCluster();

        // No file is set
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.appStartup(cluster);
        assertTrue(server.commandReceived(command));
        Mockito.verify(cluster).sendDefaultResponse(command, ZclStatus.NO_IMAGE_AVAILABLE);

        // The file is set, but was not transferred
        server.setFirmware(mockOtaFile(123, 42));
        assertTrue(server.commandReceived(command));
        assertEquals(ZigBeeOtaServerStatus.OTA_WAITING, server.getServerStatus());

        // The transfer is in progress, but the client reports another file
        server = startTransfer(cluster);
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 41));
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 986, 42));
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 124, 987, 42));
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());

        // The transfer was cancelled
        server.cancelUpgrade();
        server.commandReceived(command);

        Thread.sleep(200);
        verifyNeverApplied(cluster);
    }

    @Test
    public void upgradeEndWithErrorIsNeverApplied() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        for (ZclStatus status : new ZclStatus[] { ZclStatus.ABORT, ZclStatus.INVALID_IMAGE, ZclStatus.FAILURE,
                ZclStatus.UNKNOWN }) {
            ZclOtaUpgradeServer server = startTransfer(cluster);
            UpgradeEndCommand command = new UpgradeEndCommand(status, 123, 987, 42);
            server.commandReceived(command);
            assertEquals(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED, server.getServerStatus());
            Mockito.verify(cluster).sendDefaultResponse(command, ZclStatus.SUCCESS);
            assertFalse(server.completeUpgrade());

            // It is too late to report a success
            server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42));
            assertEquals(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED, server.getServerStatus());
        }

        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.commandReceived(new UpgradeEndCommand(ZclStatus.REQUIRE_MORE_IMAGE, 123, 987, 42));
        assertEquals(ZigBeeOtaServerStatus.OTA_WAITING, server.getServerStatus());
        assertFalse(server.completeUpgrade());

        Thread.sleep(200);
        verifyNeverApplied(cluster);
    }

    @Test
    public void completedUpgradeDoesNotAffectNextUpgrade() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42));
        await().atMost(1, SECONDS).until(
                () -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_UPGRADE_FIRMWARE_RESTARTING);

        // Another file is set while the server is waiting for the client to restart
        server.setFirmware(mockOtaFile(123, 43));
        await().during(2, SECONDS).atMost(3, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_WAITING);
        Mockito.verify(cluster, never()).sendCommand(ArgumentMatchers.any(ReadAttributesCommand.class));

        // The client must also be told to apply this file
        UpgradeEndCommand command = new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 43);
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));
        server.commandReceived(command);
        Mockito.verify(cluster, timeout(1000)).sendResponse(ArgumentMatchers.same(command),
                ArgumentMatchers.any(UpgradeEndResponse.class));
    }

    @Test
    public void cancelledUpgradeIsNotCompleted() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);

        // The upgrade is cancelled while the server is reading the new version
        Future<CommandResult> readCurrentVersionCommandFuture = mockReadCurrentVersionCommandFuture();
        Mockito.when(cluster.sendCommand(ArgumentMatchers.any(ReadAttributesCommand.class))).thenAnswer(invocation -> {
            server.cancelUpgrade();
            return readCurrentVersionCommandFuture;
        });
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42));

        await().atMost(5, SECONDS).until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_CANCELLED);
        await().during(500, TimeUnit.MILLISECONDS).atMost(1, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_CANCELLED);
    }

    @Test
    public void rejectedImageIsNeverApplied() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);

        UpgradeEndCommand command = new UpgradeEndCommand(ZclStatus.INVALID_IMAGE, 123, 987, 42);
        server.commandReceived(command);
        assertEquals(ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED, server.getServerStatus());

        // The client repeats its request once the server has given up
        server.commandReceived(command);
        Mockito.verify(cluster, Mockito.times(2)).sendDefaultResponse(command, ZclStatus.SUCCESS);
        Mockito.verify(cluster, Mockito.never()).sendCommand(ArgumentMatchers.any(UpgradeEndResponse.class));
    }

    @Test
    public void transferTimeout() throws Exception {
        ZclOtaUpgradeServer server = startTransfer(mockCluster());
        server.setTransferTimeoutPeriod(100);
        server.commandReceived(new ImageBlockCommand(0, 123, 987, 42, 500, 50, null, null));
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());

        await().atMost(1, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_UPGRADE_FAILED);
    }

    @Test
    public void newUpgradeResetsTransfer() throws Exception {
        ZclOtaUpgradeServer server = startTransfer(mockCluster());
        server.commandReceived(new ImageBlockCommand(0, 123, 987, 42, 500, 50, null, null));
        assertEquals(Integer.valueOf(50), server.getPercentageComplete());
        assertNotNull(getTransferTimer(server));

        server.setFirmware(mockOtaFile(123, 43));
        assertEquals(Integer.valueOf(0), server.getPercentageComplete());
        assertNull(getTransferTimer(server));

        // Once the transfer is complete
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));
        server.commandReceived(new UpgradeEndCommand(ZclStatus.INVALID_IMAGE, 123, 987, 43));
        assertEquals(Integer.valueOf(100), server.getPercentageComplete());
        server.setFirmwareWithoutNotify(mockOtaFile(123, 42));
        assertEquals(Integer.valueOf(0), server.getPercentageComplete());
    }

    @Test
    public void cancelWhileWaitingNotifiesListeners() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        otaStatusCapture = Collections.synchronizedList(new ArrayList<ZigBeeOtaServerStatus>());
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.appStartup(cluster);
        server.addListener(this);
        server.setFirmware(mockOtaFile(123, 42));
        assertEquals(ZigBeeOtaServerStatus.OTA_WAITING, server.getServerStatus());

        server.cancelUpgrade();
        await().atMost(1, SECONDS).until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_CANCELLED));

        // There is nothing left to cancel. Listeners may cancel the upgrade again when they are notified.
        server.cancelUpgrade();
        await().during(200, TimeUnit.MILLISECONDS).atMost(1, SECONDS).until(
                () -> Collections.frequency(otaStatusCapture, ZigBeeOtaServerStatus.OTA_CANCELLED) == 1);
    }

    @Test
    public void cancelResetsTransfer() throws Exception {
        ZclOtaUpgradeServer server = startTransfer(mockCluster());
        server.commandReceived(new ImageBlockCommand(0, 123, 987, 42, 500, 50, null, null));

        server.cancelUpgrade();
        assertEquals(Integer.valueOf(0), server.getPercentageComplete());
        assertNull(getTransferTimer(server));
    }

    @Test
    public void cancelWhileHandlingImageBlock() throws Exception {
        ZclOtaUpgradeServer server = startTransfer(mockCluster());

        // The upgrade is cancelled once the request has been accepted, if this is possible
        Thread cancel = new Thread(() -> server.cancelUpgrade());
        ImageBlockCommand command = Mockito.spy(
                new ImageBlockCommand(0, 123, 987, 42, 500, 50, null, null));
        Mockito.doAnswer(invocation -> {
            if (cancel.getState() == Thread.State.NEW) {
                cancel.start();
                cancel.join(200);
            }
            return 500;
        }).when(command).getFileOffset();
        server.commandReceived(command);
        cancel.join();

        assertEquals(ZigBeeOtaServerStatus.OTA_CANCELLED, server.getServerStatus());
        assertEquals(Integer.valueOf(0), server.getPercentageComplete());
        assertNull(getTransferTimer(server));
    }

    @Test
    public void expiredTimerDoesNotAffectNextUpgrade() throws Exception {
        ZclOtaUpgradeServer server = startTransfer(mockCluster());
        server.setTransferTimeoutPeriod(50);
        server.commandReceived(new ImageBlockCommand(0, 123, 987, 42, 500, 50, null, null));

        synchronized (server) {
            // The timer expires now, so it is too late to cancel it
            Thread.sleep(200);
            server.setFirmware(mockOtaFile(123, 43));
        }
        await().during(200, TimeUnit.MILLISECONDS).atMost(1, SECONDS)
                .until(() -> server.getServerStatus() == ZigBeeOtaServerStatus.OTA_WAITING);
    }

    @Test
    public void transferSettings() throws Exception {
        // The default settings are the same for all manufacturers
        for (int manufacturerCode : new int[] { 123, 0x1021 }) {
            ZclOtaUpgradeCluster cluster = mockCluster();
            ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
            startTransfer(server, cluster, manufacturerCode);
            assertEquals(60, requestBlock(server, cluster, manufacturerCode, 64));
            assertEquals(50, requestBlock(server, cluster, manufacturerCode, 50));
            assertEquals(300, getTransferTimer(server).getDelay(SECONDS), 5);
        }

        // The settings can be changed before the server is started
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.setDataSize(64);
        server.setTransferTimeoutPeriod(1800000);
        startTransfer(server, cluster, 123);
        assertEquals(1800, getTransferTimer(server).getDelay(SECONDS), 5);
        assertEquals(62, requestBlock(server, cluster, 123, 62));
        assertEquals(64, requestBlock(server, cluster, 123, 255));
        assertEquals(1800, getTransferTimer(server).getDelay(SECONDS), 5);

        // During a transfer, they are used from the next block
        server.setDataSize(40);
        server.setTransferTimeoutPeriod(1000000);
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());
        assertEquals(1800, getTransferTimer(server).getDelay(SECONDS), 5);
        assertEquals(40, requestBlock(server, cluster, 123, 64));
        assertEquals(1000, getTransferTimer(server).getDelay(SECONDS), 5);
    }

    private void startTransfer(ZclOtaUpgradeServer server, ZclOtaUpgradeCluster cluster, int manufacturerCode) {
        server.appStartup(cluster);
        server.setFirmware(mockOtaFile(manufacturerCode, 42));
        server.commandReceived(new QueryNextImageCommand(0, manufacturerCode, 987, 41, 0));
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());
    }

    private int requestBlock(ZclOtaUpgradeServer server, ZclOtaUpgradeCluster cluster, int manufacturerCode,
            int maximumDataSize) {
        ImageBlockCommand command = new ImageBlockCommand(0, manufacturerCode, 987, 42, 0, maximumDataSize, null, null);
        server.commandReceived(command);

        ArgumentCaptor<ImageBlockResponse> captor = ArgumentCaptor.forClass(ImageBlockResponse.class);
        Mockito.verify(cluster).sendResponse(ArgumentMatchers.same(command), captor.capture());
        return captor.getValue().getImageData().size();
    }

    @Test
    public void onlyImageBlocksAvoidFragmentation() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);
        server.commandReceived(new ImageBlockCommand(0, 123, 987, 42, 0, 50, null, null));
        server.commandReceived(new UpgradeEndCommand(ZclStatus.SUCCESS, 123, 987, 42));

        ArgumentCaptor<ZclOtaUpgradeCommand> captor = ArgumentCaptor.forClass(ZclOtaUpgradeCommand.class);
        Mockito.verify(cluster, timeout(1000).times(3)).sendResponse(ArgumentMatchers.any(), captor.capture());
        for (ZclOtaUpgradeCommand response : captor.getAllValues()) {
            assertEquals(response instanceof ImageBlockResponse, response.isAvoidFragmentation());
        }
    }

    @Test
    public void notifyDoesNotWaitForDefaultResponse() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        startTransfer(cluster);

        ArgumentCaptor<ImageNotifyCommand> captor = ArgumentCaptor.forClass(ImageNotifyCommand.class);
        Mockito.verify(cluster).sendCommand(captor.capture());
        assertTrue(captor.getValue().isDisableDefaultResponse());
    }

    @Test
    public void queryNextImageRestartsTransfer() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = startTransfer(cluster);
        await().atMost(1, SECONDS)
                .until(() -> otaStatusCapture.contains(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS));

        // The client restarts from the beginning: it must be offered the file again, and not an error
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));

        ArgumentCaptor<QueryNextImageResponse> captor = ArgumentCaptor.forClass(QueryNextImageResponse.class);
        Mockito.verify(cluster, Mockito.times(2)).sendResponse(ArgumentMatchers.any(QueryNextImageCommand.class),
                captor.capture());
        assertEquals(ZclStatus.SUCCESS, captor.getAllValues().get(1).getStatus());
        assertEquals(Integer.valueOf(42), captor.getAllValues().get(1).getFileVersion());
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());

        // Listeners use OTA_STARTED to progress to the next step, so it must be sent only once
        await().atMost(1, SECONDS).until(() -> Collections.frequency(otaStatusCapture,
                ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS) == 2);
        assertEquals(1, Collections.frequency(otaStatusCapture, ZigBeeOtaServerStatus.OTA_STARTED));
    }

    @Test
    public void imageRequestedBeforeEndOfQuery() throws Exception {
        // The client requests the image as soon as it receives the response, before the server has handled the query
        for (ZclOtaUpgradeCommand request : new ZclOtaUpgradeCommand[] {
                new ImageBlockCommand(0, 123, 987, 42, 0, 50, null, null),
                new ImagePageCommand(0, 123, 987, 42, 0, 50, 40, 1, null) }) {
            ZclOtaUpgradeCluster cluster = mockCluster();
            ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
            runDuringQueryResponse(cluster, () -> server.commandReceived(request));
            startTransfer(server, cluster, 123);

            Mockito.verify(cluster, timeout(1000)).sendResponse(ArgumentMatchers.same(request),
                    ArgumentMatchers.any(ImageBlockResponse.class));
            Mockito.verify(cluster, never()).sendDefaultResponse(ArgumentMatchers.any(), ArgumentMatchers.any());
        }
    }

    @Test
    public void cancelWhileHandlingQuery() throws Exception {
        // The upgrade is cancelled once the server has decided to offer the file
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.appStartup(cluster);
        server.setFirmware(mockOtaFile(123, 42));
        Thread cancel = runDuringQueryResponse(cluster, () -> server.cancelUpgrade());
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));
        cancel.join();
        assertEquals(ZigBeeOtaServerStatus.OTA_CANCELLED, server.getServerStatus());
        assertNull(getTransferTimer(server));

        // The upgrade is cancelled before that, once the server has checked that it has a file
        server.setFirmware(mockOtaFile(123, 42));
        QueryNextImageCommand query = new QueryNextImageCommand(0, 123, 987, 41, 0);
        Thread queryThread = new Thread(() -> server.commandReceived(query));
        synchronized (server) {
            queryThread.start();
            await().atMost(1, SECONDS).until(() -> queryThread.getState() == Thread.State.BLOCKED);
            server.cancelUpgrade();
        }
        queryThread.join();
        assertEquals(ZigBeeOtaServerStatus.OTA_CANCELLED, server.getServerStatus());
        ArgumentCaptor<QueryNextImageResponse> captor = ArgumentCaptor.forClass(QueryNextImageResponse.class);
        Mockito.verify(cluster).sendResponse(ArgumentMatchers.same(query), captor.capture());
        assertEquals(ZclStatus.NO_IMAGE_AVAILABLE, captor.getValue().getStatus());
    }

    @Test
    public void firmwareSetWhileWaitingForListeners() throws Exception {
        ZclOtaUpgradeCluster cluster = mockCluster();
        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.appStartup(cluster);

        // Another file is set before the listener returns its own. The server must not be locked in the meantime.
        ZigBeeOtaFile listenerFile = mockOtaFile(123, 42);
        ZigBeeOtaFile userFile = mockOtaFile(123, 43);
        ZigBeeOtaStatusCallback listener = Mockito.mock(ZigBeeOtaStatusCallback.class);
        Mockito.when(listener.otaIncomingRequest(ArgumentMatchers.any())).thenAnswer(invocation -> {
            server.setFirmware(userFile);
            return listenerFile;
        });
        server.addListener(listener);
        server.commandReceived(new QueryNextImageCommand(0, 123, 987, 41, 0));

        ArgumentCaptor<QueryNextImageResponse> captor = ArgumentCaptor.forClass(QueryNextImageResponse.class);
        Mockito.verify(cluster).sendResponse(ArgumentMatchers.any(QueryNextImageCommand.class), captor.capture());
        assertEquals(ZclStatus.SUCCESS, captor.getValue().getStatus());
        assertEquals(Integer.valueOf(43), captor.getValue().getFileVersion());
        assertEquals(ZigBeeOtaServerStatus.OTA_TRANSFER_IN_PROGRESS, server.getServerStatus());
    }

    /**
     * Runs a task in another thread when the server sends its {@link QueryNextImageResponse}. The response is delayed
     * until the end of the task if this is possible.
     */
    private Thread runDuringQueryResponse(ZclOtaUpgradeCluster cluster, Runnable task) {
        Thread thread = new Thread(task);
        Mockito.when(cluster.sendResponse(ArgumentMatchers.any(QueryNextImageCommand.class),
                ArgumentMatchers.any(QueryNextImageResponse.class))).thenAnswer(invocation -> {
                    if (thread.getState() == Thread.State.NEW) {
                        thread.start();
                        thread.join(200);
                    }
                    return null;
                });
        return thread;
    }

    private ZclOtaUpgradeCluster mockCluster() throws Exception {
        ZclOtaUpgradeCluster cluster = Mockito.mock(ZclOtaUpgradeCluster.class);
        Mockito.when(cluster.getNotificationService()).thenReturn(new NotificationService());

        // The client status must not override the status that is reported in the UpgradeEndCommand
        ZclAttribute attribute = Mockito.mock(ZclAttribute.class);
        Mockito.when(attribute.readValue(ArgumentMatchers.anyLong())).thenReturn(ImageUpgradeStatus.NORMAL.getId());
        Mockito.when(cluster.getAttribute(ZclOtaUpgradeCluster.ATTR_IMAGEUPGRADESTATUS)).thenReturn(attribute);

        Future<CommandResult> upgradeEndResponseFuture = mockUpgradeEndResponseCommandFuture();
        Mockito.when(cluster.sendResponse(ArgumentMatchers.any(UpgradeEndCommand.class),
                ArgumentMatchers.any(UpgradeEndResponse.class))).thenReturn(upgradeEndResponseFuture);
        Mockito.when(cluster.sendCommand(ArgumentMatchers.any(UpgradeEndResponse.class)))
                .thenReturn(upgradeEndResponseFuture);
        Future<CommandResult> readCurrentVersionCommandFuture = mockReadCurrentVersionCommandFuture();
        Mockito.when(cluster.sendCommand(ArgumentMatchers.any(ReadAttributesCommand.class)))
                .thenReturn(readCurrentVersionCommandFuture);
        return cluster;
    }

    private ScheduledFuture<?> getTransferTimer(ZclOtaUpgradeServer server) throws Exception {
        return TestUtilities.getField(ZclOtaUpgradeServer.class, server, "timerTask");
    }

    private void verifyNeverApplied(ZclOtaUpgradeCluster cluster) {
        Mockito.verify(cluster, never()).sendCommand(ArgumentMatchers.any(UpgradeEndResponse.class));
        Mockito.verify(cluster, never()).sendResponse(ArgumentMatchers.any(UpgradeEndCommand.class),
                ArgumentMatchers.any(UpgradeEndResponse.class));
    }

    private ZigBeeOtaFile mockOtaFile(int manufacturerCode, int fileVersion) {
        ZigBeeOtaFile otaFile = Mockito.mock(ZigBeeOtaFile.class);
        Mockito.when(otaFile.getManufacturerCode()).thenReturn(manufacturerCode);
        Mockito.when(otaFile.getImageType()).thenReturn(987);
        Mockito.when(otaFile.getFileVersion()).thenReturn(fileVersion);
        Mockito.when(otaFile.getImageSize()).thenReturn(1000);
        Mockito.when(otaFile.getImageData(ArgumentMatchers.anyInt(), ArgumentMatchers.anyInt()))
                .thenAnswer(invocation -> new ByteArray(new byte[(Integer) invocation.getArgument(1)]));
        return otaFile;
    }

    private ZclOtaUpgradeServer startTransfer(ZclOtaUpgradeCluster cluster) {
        otaStatusCapture = Collections.synchronizedList(new ArrayList<ZigBeeOtaServerStatus>());

        ZclOtaUpgradeServer server = new ZclOtaUpgradeServer();
        server.addListener(this);
        startTransfer(server, cluster, 123);
        return server;
    }

    private Future<CommandResult> mockUpgradeEndResponseCommandFuture() throws Exception {
        // Prepare response for the future returned by sendCommand
        CommandResult upgradeEndResponseCommandResult = Mockito.mock(CommandResult.class);
        Mockito.when(upgradeEndResponseCommandResult.isSuccess()).thenReturn(Boolean.TRUE);

        // Prepare the future returned by sendCommand
        @SuppressWarnings("unchecked")
        Future<CommandResult> upgradeEndResponseFuture = Mockito.mock(Future.class);
        Mockito.when(upgradeEndResponseFuture.get()).thenReturn(upgradeEndResponseCommandResult);

        return upgradeEndResponseFuture;
    }

    private Future<CommandResult> mockReadCurrentVersionCommandFuture() throws Exception {
        // Prepare response for the future returned by sendCommand
        CommandResult readCurrentVersionCommandResult = Mockito.mock(CommandResult.class);
        Mockito.when(readCurrentVersionCommandResult.isSuccess()).thenReturn(Boolean.TRUE);

        // Prepare the records for the response
        ReadAttributeStatusRecord record = Mockito.mock(ReadAttributeStatusRecord.class);
        Mockito.when(record.getStatus()).thenReturn(ZclStatus.SUCCESS);
        Mockito.when(record.getAttributeValue()).thenReturn(42);
        List<ReadAttributeStatusRecord> records = new ArrayList<>();
        records.add(record);

        ReadAttributesResponse currentVersionResponse = Mockito.mock(ReadAttributesResponse.class);
        Mockito.when(currentVersionResponse.getRecords()).thenReturn(records);
        Mockito.when(readCurrentVersionCommandResult.getResponse()).thenReturn(currentVersionResponse);

        // Prepare the future returned by sendCommand
        @SuppressWarnings("unchecked")
        Future<CommandResult> readCurrentVersionCommandFuture = Mockito.mock(Future.class);
        Mockito.when(readCurrentVersionCommandFuture.get()).thenReturn(readCurrentVersionCommandResult);

        return readCurrentVersionCommandFuture;
    }

    @Override
    public void otaStatusUpdate(ZigBeeOtaServerStatus status, int percent) {
        otaStatusCapture.add(status);
    }

}
