package com.assetpulse.service;

import com.assetpulse.dto.Dtos.AllocationPayload;
import com.assetpulse.dto.Dtos.DecisionPayload;
import com.assetpulse.dto.Dtos.ReturnPayload;
import com.assetpulse.exception.ApiException;
import com.assetpulse.model.*;
import com.assetpulse.repository.AssetRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private AssetRequestRepository requests;
    @Mock
    private AssetService assetService;

    @InjectMocks
    private RequestService service;

    private User manager;
    private User employee;
    private User admin;
    private Asset asset;

    @BeforeEach
    void setUp() {
        manager = new User();
        manager.setId(2L);
        manager.setName("Manager");
        manager.setRole(Role.MANAGER);

        employee = new User();
        employee.setId(3L);
        employee.setName("Alice");
        employee.setRole(Role.EMPLOYEE);
        employee.setManager(manager);

        admin = new User();
        admin.setId(1L);
        admin.setName("Admin");
        admin.setRole(Role.ADMIN);

        asset = new Asset();
        asset.setId(100L);
        asset.setType(AssetType.LAPTOP);
        asset.setStatus(AssetStatus.AVAILABLE);
    }

    @Test
    void createAllocation_employeeWithManagerStartsPendingManager() {
        when(requests.save(any(AssetRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        AssetRequest req = service.createAllocation(employee, new AllocationPayload(AssetType.LAPTOP, null, "Need laptop"));

        assertThat(req.getStatus()).isEqualTo(RequestStatus.PENDING_MANAGER);
        assertThat(req.getType()).isEqualTo(RequestType.ALLOCATION);
        assertThat(req.getRequestedAssetType()).isEqualTo(AssetType.LAPTOP);
    }

    @Test
    void createAllocation_managerSkipsToPendingAdmin() {
        when(requests.save(any(AssetRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        AssetRequest req = service.createAllocation(manager, new AllocationPayload(AssetType.MONITOR, null, "Dual screen"));

        assertThat(req.getStatus()).isEqualTo(RequestStatus.PENDING_ADMIN);
    }

    @Test
    void managerDecision_approvesAndMovesToPendingAdmin() {
        AssetRequest req = new AssetRequest();
        req.setId(5L);
        req.setRequester(employee);
        req.setStatus(RequestStatus.PENDING_MANAGER);

        when(requests.findById(5L)).thenReturn(Optional.of(req));
        when(requests.save(any(AssetRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        AssetRequest updated = service.managerDecision(5L, new DecisionPayload(true, "Approved", null), manager);

        assertThat(updated.getStatus()).isEqualTo(RequestStatus.PENDING_ADMIN);
        assertThat(updated.getManagerReviewer()).isEqualTo(manager);
    }

    @Test
    void adminDecision_approvesAllocationAndCallsAllocate() {
        AssetRequest req = new AssetRequest();
        req.setId(6L);
        req.setType(RequestType.ALLOCATION);
        req.setRequestedAssetType(AssetType.LAPTOP);
        req.setRequester(employee);
        req.setStatus(RequestStatus.PENDING_ADMIN);

        when(requests.findById(6L)).thenReturn(Optional.of(req));
        when(assetService.get(100L)).thenReturn(asset);
        when(requests.save(any(AssetRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        AssetRequest updated = service.adminDecision(6L, new DecisionPayload(true, "Assigned", 100L), admin);

        assertThat(updated.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(updated.getAsset()).isEqualTo(asset);
        verify(assetService).allocate(asset, employee, "Request #6");
    }

    @Test
    void createReturn_rejectsUnassignedAsset() {
        when(assetService.get(100L)).thenReturn(asset);

        assertThatThrownBy(() -> service.createReturn(employee, new ReturnPayload(100L, "Done")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("allocated to you");
    }

    @Test
    void cancel_forbidsOtherUser() {
        AssetRequest req = new AssetRequest();
        req.setId(7L);
        req.setRequester(employee);
        req.setStatus(RequestStatus.PENDING_MANAGER);
        when(requests.findById(7L)).thenReturn(Optional.of(req));

        assertThatThrownBy(() -> service.cancel(7L, manager))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Not your request");
    }
}
