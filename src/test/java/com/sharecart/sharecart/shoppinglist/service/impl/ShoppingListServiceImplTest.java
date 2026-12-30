package com.sharecart.sharecart.shoppinglist.service.impl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sharecart.sharecart.invite.repository.InviteTokenRepository;
import com.sharecart.sharecart.item.repository.ItemRepository;
import com.sharecart.sharecart.shoppinglist.model.ShoppingList;
import com.sharecart.sharecart.shoppinglist.repository.ListMemberRepository;
import com.sharecart.sharecart.shoppinglist.repository.ShoppingListRepository;
import com.sharecart.sharecart.user.model.User;
import com.sharecart.sharecart.user.repository.UserRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
class ShoppingListServiceImplTest {

    @Mock
    private ShoppingListRepository shoppingListRepository;
    @Mock
    private ListMemberRepository listMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ItemRepository itemRepository;
    @Mock
    private InviteTokenRepository inviteTokenRepository;

    private ShoppingListServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ShoppingListServiceImpl(
                shoppingListRepository,
                listMemberRepository,
                userRepository,
                itemRepository,
                inviteTokenRepository
        );
    }

    @Test
    void shouldDeleteListDependenciesWhenRequesterIsOwner() {
        UUID listId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        ShoppingList list = ShoppingList.builder()
                .id(listId)
                .owner(User.builder().id(ownerId).build())
                .build();
        when(shoppingListRepository.findById(listId)).thenReturn(Optional.of(list));

        service.deleteList(listId, ownerId);

        verify(inviteTokenRepository).deleteAllByShoppingListId(listId);
        verify(itemRepository).deleteAllByShoppingListId(listId);
        verify(listMemberRepository).deleteAllByShoppingListId(listId);
        verify(shoppingListRepository).delete(list);
    }

    @Test
    void shouldRejectDeleteFromNonOwner() {
        UUID listId = UUID.randomUUID();
        ShoppingList list = ShoppingList.builder()
                .id(listId)
                .owner(User.builder().id(UUID.randomUUID()).build())
                .build();
        when(shoppingListRepository.findById(listId)).thenReturn(Optional.of(list));

        assertThrows(
                AccessDeniedException.class,
                () -> service.deleteList(listId, UUID.randomUUID())
        );

        verify(shoppingListRepository, never()).delete(list);
    }
}
