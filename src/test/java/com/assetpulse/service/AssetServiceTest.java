package com.assetpulse.service;

import com.assetpulse.dto.Dtos.AssetPayload;
import com.assetpulse.exception.ApiException;
import com.assetpulse.model.*;
import com.assetpulse.repository.AssetRepository;
import com.assetpulse.repository.AssetTransactionRepository;
import com.assetpulse.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    @Mock
    private AssetRepository assets;
    @Mock
    private UserRepository users;
    @Mock
    private AssetTransactionRepository transactions;

    @InjectMocks
    private AssetService service;

    private User employee;
    private Asset availableAsset;

    @BeforeEach
    void setUp() {
        employee = new User();
        employee.setId(10L);
        employee.setName("Alice");
        employee.setEmail("alice@assetpulse.com");
        employee.setRole(Role.EMPLOYEE);

        availableAsset = new Asset();
        availableAsset.setId(1L);
        availableAsset.setAssetTag("AST-12345678");
        availableAsset.setName("MacBook Pro");
        availableAsset.setType(AssetType.LAPTOP);
        availableAsset.setStatus(AssetStatus.AVAILABLE);
    }

    @Test
    void create_generatesTagAndDefaultsToAvailable() {
        AssetPayload payload = new AssetPayload(
                "MacBook Pro", AssetType.LAPTOP, "Apple", "M3", "SN-001",
                null, null, BigDecimal.valueOf(2000), null, null, "HQ", null
        );
        when(assets.existsByAssetTag(anyString())).thenReturn(false);
        when(assets.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));

        Asset created = service.create(payload);

        assertThat(created.getAssetTag()).startsWith("AST-");
        assertThat(created.getStatus()).isEqualTo(AssetStatus.AVAILABLE);
        assertThat(created.getName()).isEqualTo("MacBook Pro");
        verify(assets).save(any(Asset.class));
    }

    @Test
    void create_rejectsAllocatedInitialStatus() {
        AssetPayload payload = new AssetPayload(
                "Monitor", AssetType.MONITOR, "Dell", "U2723QE", "SN-002",
                AssetStatus.ALLOCATED, null, null, null, null, null, null
        );

        assertThatThrownBy(() -> service.create(payload))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("ALLOCATED");
    }

    @Test
    void search_delegatesToRepositoryWithNormalizedQueryAndPageable() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<Asset> page = new PageImpl<>(List.of(availableAsset), pageable, 1);
        when(assets.search(AssetStatus.AVAILABLE, AssetType.LAPTOP, "mac", pageable)).thenReturn(page);

        Page<Asset> result = service.search(AssetStatus.AVAILABLE, AssetType.LAPTOP, "  mac  ", pageable);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getAssetTag()).isEqualTo("AST-12345678");
        verify(assets).search(AssetStatus.AVAILABLE, AssetType.LAPTOP, "mac", pageable);
    }

    @Test
    void checkOut_stripsQrPrefixAndLogsTransaction() {
        when(assets.findByAssetTag("AST-12345678")).thenReturn(Optional.of(availableAsset));
        when(assets.save(any(Asset.class))).thenAnswer(inv -> inv.getArgument(0));

        Asset updated = service.checkOut("ASSETPULSE:AST-12345678", employee, null);

        assertThat(updated.getStatus()).isEqualTo(AssetStatus.CHECKED_OUT);
        assertThat(updated.getAssignedTo()).isEqualTo(employee);
        verify(transactions).save(argThat(t -> t.getAction() == TransactionAction.CHECK_OUT));
    }

    @Test
    void checkIn_forbidsOtherEmployee() {
        User other = new User();
        other.setId(99L);
        other.setRole(Role.EMPLOYEE);

        availableAsset.setStatus(AssetStatus.CHECKED_OUT);
        availableAsset.setAssignedTo(employee);
        when(assets.findByAssetTag("AST-12345678")).thenReturn(Optional.of(availableAsset));

        assertThatThrownBy(() -> service.checkIn("AST-12345678", other))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("current holder");
    }

    @Test
    void retire_conflictsWhenAssetAssigned() {
        availableAsset.setAssignedTo(employee);
        when(assets.findById(1L)).thenReturn(Optional.of(availableAsset));

        assertThatThrownBy(() -> service.retire(1L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("assigned");
    }
}
