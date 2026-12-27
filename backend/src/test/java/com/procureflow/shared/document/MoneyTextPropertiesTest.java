package com.procureflow.shared.document;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.StringLength;

/**
 * {@link MoneyText} formatting invariants: formatted output always parses
 * back to the same minor units, and the currency prefix is preserved.
 */
class MoneyTextPropertiesTest {

    @Property
    void formattedAmountParsesBackToTheSameMinorUnits(
            @ForAll @LongRange(min = -9_999_999_999L, max = 9_999_999_999L) long minor) {
        String formatted = MoneyText.of(minor, "MAD");

        assertThat(MoneyParse.parseMinor(formatted.substring("MAD ".length()))).isEqualTo(minor);
    }

    @Property
    void currencyIsTrimmedAndPreserved(@ForAll @StringLength(min = 1, max = 3) String currency) {
        if (currency.isBlank()) {
            return;
        }
        assertThat(MoneyText.of(12345, " " + currency + " ")).startsWith(currency.trim() + " ");
    }
}
