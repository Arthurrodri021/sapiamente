package com.platform.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Exige senha forte: mínimo 8 caracteres com ao menos uma maiúscula, uma minúscula e um número.
 * Null/blank é aceito aqui — combine com @NotBlank para obrigatoriedade.
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPasswordValidator.class)
public @interface StrongPassword {
    String message() default "Senha deve ter no mínimo 8 caracteres, incluindo maiúscula, minúscula e número";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
