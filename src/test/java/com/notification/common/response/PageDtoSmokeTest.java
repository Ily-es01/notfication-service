package com.notification.common.response;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SMOKE PageDto")
class PageDtoSmokeTest {

    @Test
    @DisplayName("de(Page) : recopie contenu, totaux, numéro et taille")
    void de() {
        PageImpl<String> page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

        PageDto<String> dto = PageDto.de(page);

        assertThat(dto.content()).containsExactly("a", "b");
        assertThat(dto.totalElements()).isEqualTo(5);
        assertThat(dto.totalPages()).isEqualTo(3);
        assertThat(dto.number()).isEqualTo(1);
        assertThat(dto.size()).isEqualTo(2);
    }

    @Test
    @DisplayName("de(Page vide) : contenu vide, 0 élément")
    void deVide() {
        PageDto<String> dto = PageDto.de(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        assertThat(dto.content()).isEmpty();
        assertThat(dto.totalElements()).isZero();
        assertThat(dto.number()).isZero();
    }
}
