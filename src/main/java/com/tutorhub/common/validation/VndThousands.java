package com.tutorhub.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.math.BigDecimal;

/** A price in whole thousands of VND, like tuition itself. {@code null} is valid; combine with {@code @NotNull}. */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = VndThousands.Validator.class)
public @interface VndThousands {

    BigDecimal THOUSAND = BigDecimal.valueOf(1_000);
    BigDecimal MAX = BigDecimal.valueOf(100_000_000);

    String message() default "must be 1,000 to 100,000,000 VND in whole thousands";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<VndThousands, BigDecimal> {

        @Override
        public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
            return value == null || isValid(value);
        }

        public static boolean isValid(BigDecimal value) {
            return value.signum() > 0 && value.compareTo(MAX) <= 0 && value.remainder(THOUSAND).signum() == 0;
        }
    }
}
