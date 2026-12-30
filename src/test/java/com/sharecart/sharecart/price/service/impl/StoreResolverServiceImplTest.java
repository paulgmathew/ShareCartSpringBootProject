package com.sharecart.sharecart.price.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sharecart.sharecart.price.dto.StoreInfoRequest;
import com.sharecart.sharecart.price.model.Store;
import com.sharecart.sharecart.price.repository.StoreRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StoreResolverServiceImplTest {

    @Mock
    private StoreRepository storeRepository;

    private StoreResolverServiceImpl storeResolverService;

    @BeforeEach
    void setUp() {
        storeResolverService = new StoreResolverServiceImpl(storeRepository);
    }

    @Test
    void shouldReuseAndUpdateConfirmedLocationWithinOneHundredMeters() {
        Store existing = Store.builder()
                .id(UUID.randomUUID())
                .name("Walmart")
                .address("Old Address")
                .latitude(32.9900)
                .longitude(-96.7000)
                .build();

        when(storeRepository.findAllByNameIgnoreCase("Walmart"))
                .thenReturn(List.of(existing));
        when(storeRepository.save(existing)).thenReturn(existing);

        Store resolved = storeResolverService.resolve(
                new StoreInfoRequest(
                        "Walmart",
                        "123 Main Street",
                        32.9902,
                        -96.7001
                )
        );

        assertEquals(existing, resolved);
        assertEquals("123 Main Street", resolved.getAddress());
        assertEquals(32.9902, resolved.getLatitude());
        assertEquals(-96.7001, resolved.getLongitude());
        verify(storeRepository).save(existing);
    }

    @Test
    void shouldCreateSeparateBranchWhenLocationIsMoreThanOneHundredMetersAway() {
        Store existing = Store.builder()
                .id(UUID.randomUUID())
                .name("Walmart")
                .address("Old Address")
                .latitude(32.9900)
                .longitude(-96.7000)
                .build();

        when(storeRepository.findAllByNameIgnoreCase("Walmart"))
                .thenReturn(List.of(existing));
        when(storeRepository.save(any(Store.class))).thenAnswer(invocation -> {
            Store created = invocation.getArgument(0);
            created.setId(UUID.randomUUID());
            return created;
        });

        Store resolved = storeResolverService.resolve(
                new StoreInfoRequest(
                        "Walmart",
                        "456 Different Street",
                        33.0100,
                        -96.7200
                )
        );

        assertNotSame(existing, resolved);
        assertEquals("456 Different Street", resolved.getAddress());
        assertEquals(33.0100, resolved.getLatitude());
        assertEquals(-96.7200, resolved.getLongitude());
    }
}
