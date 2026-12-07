package com.platform.shared.service;

import com.platform.shared.entity.TrailNode;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserTrailProgress;
import com.platform.shared.repository.TrailNodeRepository;
import com.platform.shared.repository.UserTrailProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrailServiceTest {

    @Mock TrailNodeRepository trailNodeRepository;
    @Mock UserTrailProgressRepository userTrailProgressRepository;
    @InjectMocks TrailService trailService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
    }

    private TrailNode node(int id, int position) {
        TrailNode n = new TrailNode();
        n.setId(id);
        n.setPosition(position);
        return n;
    }

    private UserTrailProgress progress(int nodeId, String state) {
        UserTrailProgress p = new UserTrailProgress();
        UserTrailProgress.Id id = new UserTrailProgress.Id();
        id.setUserId(userId);
        id.setTrailNodeId(nodeId);
        p.setId(id);
        p.setState(state);
        return p;
    }

    @Test
    void advance_firstActivity_marksNode1DoneAndNode2Current_andReturnsTrue() {
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2)));
        when(userTrailProgressRepository.findByIdUserId(userId)).thenReturn(List.of());

        boolean advanced = trailService.advance(user);

        assertThat(advanced).isTrue();
        ArgumentCaptor<UserTrailProgress> captor = ArgumentCaptor.forClass(UserTrailProgress.class);
        verify(userTrailProgressRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues())
            .extracting(p -> p.getId().getTrailNodeId(), UserTrailProgress::getState)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(1, "DONE"),
                org.assertj.core.groups.Tuple.tuple(2, "CURRENT"));
    }

    @Test
    void advance_withCurrentNode_marksItDoneAndNextBecomesCurrent_andReturnsTrue() {
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2), node(3, 3)));
        UserTrailProgress current = progress(2, "CURRENT");
        when(userTrailProgressRepository.findByIdUserId(userId))
            .thenReturn(List.of(progress(1, "DONE"), current));

        boolean advanced = trailService.advance(user);

        assertThat(advanced).isTrue();
        assertThat(current.getState()).isEqualTo("DONE");
        assertThat(current.getCompletedAt()).isNotNull();

        ArgumentCaptor<UserTrailProgress> captor = ArgumentCaptor.forClass(UserTrailProgress.class);
        verify(userTrailProgressRepository, times(2)).save(captor.capture());
        UserTrailProgress next = captor.getAllValues().get(1);
        assertThat(next.getId().getTrailNodeId()).isEqualTo(3);
        assertThat(next.getState()).isEqualTo("CURRENT");
        assertThat(next.getStartedAt()).isNotNull();
    }

    @Test
    void advance_lastNodeCurrent_marksItDoneWithoutNext_andReturnsTrue() {
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2)));
        UserTrailProgress current = progress(2, "CURRENT");
        when(userTrailProgressRepository.findByIdUserId(userId))
            .thenReturn(List.of(progress(1, "DONE"), current));

        boolean advanced = trailService.advance(user);

        assertThat(advanced).isTrue();
        assertThat(current.getState()).isEqualTo("DONE");
        // apenas o nó atual é salvo — não existe próximo nó para virar CURRENT
        verify(userTrailProgressRepository, times(1)).save(any(UserTrailProgress.class));
        verify(userTrailProgressRepository).save(current);
    }

    @Test
    void advance_trailComplete_noCurrentNode_returnsFalseAndSavesNothing() {
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2)));
        when(userTrailProgressRepository.findByIdUserId(userId))
            .thenReturn(List.of(progress(1, "DONE"), progress(2, "DONE")));

        boolean advanced = trailService.advance(user);

        assertThat(advanced).isFalse();
        verify(userTrailProgressRepository, never()).save(any());
    }

    @Test
    void advance_noActiveNodes_returnsFalse() {
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc()).thenReturn(List.of());

        boolean advanced = trailService.advance(user);

        assertThat(advanced).isFalse();
        verify(userTrailProgressRepository, never()).findByIdUserId(any());
        verify(userTrailProgressRepository, never()).save(any());
    }

    // ---------- reachedPosition (desbloqueio da roleta) ----------

    @Test
    void reachedPosition_semProgresso_retorna1() {
        when(userTrailProgressRepository.findByIdUserId(userId)).thenReturn(List.of());
        assertThat(trailService.reachedPosition(userId)).isEqualTo(1);
    }

    @Test
    void reachedPosition_usaMaiorNoCurrentOuDone() {
        when(userTrailProgressRepository.findByIdUserId(userId))
            .thenReturn(List.of(progress(1, "DONE"), progress(2, "CURRENT")));
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2), node(3, 3)));

        assertThat(trailService.reachedPosition(userId)).isEqualTo(2);
    }

    @Test
    void reachedPosition_trilhaCompleta_retornaUltimaPosicao() {
        when(userTrailProgressRepository.findByIdUserId(userId))
            .thenReturn(List.of(progress(1, "DONE"), progress(2, "DONE"), progress(3, "DONE")));
        when(trailNodeRepository.findByActiveTrueOrderByPositionAsc())
            .thenReturn(List.of(node(1, 1), node(2, 2), node(3, 3)));

        assertThat(trailService.reachedPosition(userId)).isEqualTo(3);
    }
}
