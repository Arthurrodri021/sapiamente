package com.platform.modules.profile;

import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AvatarServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserAvatarRepository userAvatarRepository;
    @Mock com.platform.modules.avatars.AvatarCollectionService avatarCollectionService;
    @InjectMocks AvatarService avatarService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final byte[] WEBP_MAGIC = {'R', 'I', 'F', 'F', 0x10, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
    }

    private MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "avatar.bin", "application/octet-stream", content);
    }

    // ---------- upload ----------

    @Test
    void upload_validPngByMagicBytes_upsertsWithDetectedContentType() {
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.empty());

        // Content-Type do cliente mente ("application/octet-stream") — magic bytes decidem
        avatarService.upload("ana@x.com", file(PNG_MAGIC));

        ArgumentCaptor<UserAvatar> captor = ArgumentCaptor.forClass(UserAvatar.class);
        verify(userAvatarRepository).save(captor.capture());
        UserAvatar saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.getContentType()).isEqualTo("image/png");
        assertThat(saved.getData()).isEqualTo(PNG_MAGIC);
    }

    @Test
    void upload_lockedTemplate_isForbiddenAndNothingIsSaved() {
        when(avatarCollectionService.isUsable(userId, "rena-natal")).thenReturn(false);

        assertThatThrownBy(() -> avatarService.upload("ana@x.com", file(PNG_MAGIC), "rena-natal"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
        verify(userAvatarRepository, never()).save(any());
    }

    @Test
    void upload_unlockedTemplate_isSaved() {
        when(avatarCollectionService.isUsable(userId, "sapo")).thenReturn(true);
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.empty());

        avatarService.upload("ana@x.com", file(PNG_MAGIC), "sapo");

        verify(userAvatarRepository).save(any(UserAvatar.class));
    }

    @Test
    void upload_existingAvatar_isReplacedInPlace() {
        UserAvatar existing = UserAvatar.builder()
            .userId(userId).contentType("image/png").data(PNG_MAGIC)
            .build();
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.of(existing));

        avatarService.upload("ana@x.com", file(JPEG_MAGIC));

        verify(userAvatarRepository).save(existing);
        assertThat(existing.getContentType()).isEqualTo("image/jpeg");
        assertThat(existing.getData()).isEqualTo(JPEG_MAGIC);
    }

    @Test
    void upload_webpByMagicBytes_isAccepted() {
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.empty());

        avatarService.upload("ana@x.com", file(WEBP_MAGIC));

        ArgumentCaptor<UserAvatar> captor = ArgumentCaptor.forClass(UserAvatar.class);
        verify(userAvatarRepository).save(captor.capture());
        assertThat(captor.getValue().getContentType()).isEqualTo("image/webp");
    }

    @Test
    void upload_unsupportedType_isBadRequest_andNothingIsSaved() {
        byte[] notAnImage = "GIF89a-ou-texto-qualquer".getBytes();

        assertThatThrownBy(() -> avatarService.upload("ana@x.com", file(notAnImage)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userAvatarRepository, never()).save(any());
    }

    @Test
    void upload_fileAbove1MB_isBadRequest() {
        byte[] tooBig = Arrays.copyOf(PNG_MAGIC, (int) AvatarService.MAX_SIZE_BYTES + 1);

        assertThatThrownBy(() -> avatarService.upload("ana@x.com", file(tooBig)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("1MB")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userAvatarRepository, never()).save(any());
    }

    @Test
    void upload_emptyFile_isBadRequest() {
        assertThatThrownBy(() -> avatarService.upload("ana@x.com", file(new byte[0])))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userAvatarRepository, never()).save(any());
    }

    @Test
    void upload_unknownUser_isNotFound() {
        when(userRepository.findByEmail("ghost@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> avatarService.upload("ghost@x.com", file(PNG_MAGIC)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- get ----------

    @Test
    void get_withoutAvatar_isNotFound() {
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> avatarService.get("ana@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void get_existingAvatar_returnsBytesAndContentType() {
        UserAvatar avatar = UserAvatar.builder()
            .userId(userId).contentType("image/jpeg").data(JPEG_MAGIC)
            .build();
        when(userAvatarRepository.findById(userId)).thenReturn(Optional.of(avatar));

        UserAvatar found = avatarService.get("ana@x.com");

        assertThat(found.getContentType()).isEqualTo("image/jpeg");
        assertThat(found.getData()).isEqualTo(JPEG_MAGIC);
    }
}
