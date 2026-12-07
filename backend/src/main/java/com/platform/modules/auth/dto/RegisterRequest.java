package com.platform.modules.auth.dto;

import com.platform.shared.validation.StrongPassword;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RegisterRequest(
    @NotBlank(message = "Nome é obrigatório")
    @Size(min = 2, max = 100, message = "Nome deve ter entre 2 e 100 caracteres")
    String name,

    @NotBlank(message = "E-mail é obrigatório")
    @Email(message = "E-mail inválido")
    String email,

    @NotBlank(message = "Senha é obrigatória")
    @StrongPassword
    String password,

    @Past(message = "Data de nascimento deve ser no passado")
    LocalDate birthDate,

    @AssertTrue(message = "É necessário aceitar os Termos de Uso")
    boolean acceptedTerms,

    /** Origem do cadastro (divulgação) — opcional. */
    SignupOrigin origin
) {
    public RegisterRequest(String name, String email, String password, LocalDate birthDate, boolean acceptedTerms) {
        this(name, email, password, birthDate, acceptedTerms, null);
    }
}
