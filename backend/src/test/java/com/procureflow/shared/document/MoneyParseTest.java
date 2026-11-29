package com.procureflow.shared.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyParseTest {

    @Test
    void acceptsDotAndCommaDecimals() {
        assertThat(MoneyParse.parseMinor("1234.56")).isEqualTo(123456);
        assertThat(MoneyParse.parseMinor("1234,56")).isEqualTo(123456);
        assertThat(MoneyParse.parseMinor("1,234.56")).isEqualTo(123456);
        assertThat(MoneyParse.parseMinor("1.234,56")).isEqualTo(123456);
        assertThat(MoneyParse.parseMinor(" 1 234,56 ")).isEqualTo(123456);
        assertThat(MoneyParse.parseMinor("-1.234,56")).isEqualTo(-123456);
    }

    @Test
    void treatsShortCommaAsDecimalAndLongCommaAsGrouping() {
        assertThat(MoneyParse.parseMinor("1,50")).isEqualTo(150);
        assertThat(MoneyParse.parseMinor("1,234")).isEqualTo(123400);
        assertThat(MoneyParse.parseMinor("12,345")).isEqualTo(1234500);
    }

    @Test
    void rejectsInvalidOrOverPreciseAmounts() {
        assertThatThrownBy(() -> MoneyParse.parseMinor(""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MoneyParse.parseMinor("abc"))
                .isInstanceOf(NumberFormatException.class);
        assertThatThrownBy(() -> MoneyParse.parseMinor("12.345"))
                .isInstanceOf(ArithmeticException.class);
    }
}
