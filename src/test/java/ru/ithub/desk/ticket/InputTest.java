package ru.ithub.desk.ticket;

import static org.assertj.core.api.Assertions.*;
import static ru.ithub.desk.ticket.TicketData.*;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class InputTest {
    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();

    @AfterAll
    static void close() {
        FACTORY.close();
    }

    @Test
    void normalizesTitleAndSetsDefaultPriority() {
        var input = new Create("  Вход  ", null, 2L, null, null);
        assertThat(validator.validate(input)).isEmpty();
        assertThat(input.title()).isEqualTo("Вход");
        assertThat(input.priority()).isEqualTo(Priority.MEDIUM);
    }

    @Test
    void missingTitleAndCategoryRejected() {
        assertThat(validator.validate(new Create(" \t", null, null, null, null))).hasSize(2);
        assertThat(validator.validate(new Create(null, null, 0L, null, null))).hasSize(2);
    }

    @Test
    void lengthLimitsAreInclusive() {
        assertThat(
                        validator.validate(
                                new Create("x".repeat(200), "a".repeat(5000), 1L, null, null)))
                .isEmpty();
        assertThat(
                        validator.validate(
                                new Create("x".repeat(201), "a".repeat(5001), 1L, null, null)))
                .hasSize(2);
    }

    @Test
    void editsAndTransitionsRequireValues() {
        assertThat(validator.validate(new Edit(null, null, null))).hasSize(1);
        assertThat(validator.validate(new Transition(null))).hasSize(1);
    }

    @Test
    void rejectsUnboundedAndNegativePagination() {
        assertThatThrownBy(() -> new Filter(null, null, null, null, -1, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filter(null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Filter(null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
