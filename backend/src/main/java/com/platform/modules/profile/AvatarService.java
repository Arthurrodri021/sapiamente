package com.platform.modules.profile;

import com.platform.modules.avatars.AvatarCollectionService;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.image.ImageValidation;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class AvatarService {

    public static final long MAX_SIZE_BYTES = 1024 * 1024; // 1MB

    private final UserRepository userRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final AvatarCollectionService avatarCollectionService;

    @Transactional
    public void upload(String email, MultipartFile file) {
        upload(email, file, null);
    }

    /**
     * @param templateId ícone da coleção sendo aplicado (null = foto própria). Ícone bloqueado →
     *                   403: os ícones além dos iniciais são ganhos no prêmio diário.
     */
    @Transactional
    public void upload(String email, MultipartFile file, String templateId) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        if (templateId != null && !templateId.isBlank()
            && !avatarCollectionService.isUsable(user.getId(), templateId)) {
            throw BusinessException.forbidden("Este ícone ainda está bloqueado. Ganhe-o no prêmio diário.");
        }

        if (file == null || file.isEmpty()) {
            throw BusinessException.badRequest("Arquivo de imagem é obrigatório");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw BusinessException.badRequest("A imagem deve ter no máximo 1MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw BusinessException.badRequest("Não foi possível ler o arquivo enviado");
        }

        String contentType = ImageValidation.detectContentType(bytes);
        if (contentType == null) {
            throw BusinessException.badRequest("Formato de imagem não suportado. Use JPEG, PNG ou WebP");
        }

        UserAvatar avatar = userAvatarRepository.findById(user.getId())
            .orElseGet(() -> UserAvatar.builder().userId(user.getId()).build());
        avatar.setContentType(contentType);
        avatar.setData(bytes);
        avatar.setUpdatedAt(Instant.now());
        userAvatarRepository.save(avatar);

        log.info("event=avatar_uploaded user_id={} content_type={} size_bytes={}",
            user.getId(), contentType, bytes.length);
    }

    @Transactional(readOnly = true)
    public UserAvatar get(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        return userAvatarRepository.findById(user.getId())
            .orElseThrow(() -> BusinessException.notFound("Avatar"));
    }
}
