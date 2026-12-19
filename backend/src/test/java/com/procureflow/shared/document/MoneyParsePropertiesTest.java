package com.procureflow.shared.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import net.jqwik.api.constraints.StringLength;

/**
 * Generated-case invariants for {@link MoneyParse}: every supported human
 * format round-trips to the same minor units, over-precise inputs are
 * rejected instead of rounded, and arbitrary text only ever fails with the
 * documented exception types.
 */
class MoneyParsePropertiesTest {

    private static final long LIMIT = 1_000_000_000_000L;

    @Property
    void dotDecimalRoundTrips(@ForAll @LongRange(min = -LIMIT, max = LIMIT) long minor) {
        assertThat(MoneyParse.parseMinor(plainDecimal(minor, '.'))).isEqualTo(minor);
    }

    @Property
    void commaDecimalRoundTrips(@ForAll @LongRange(min = -LIMIT, max = LIMIT) long minor) {
        assertThat(MoneyParse.parseMinor(plainDecimal(minor, ','))).isEqualTo(minor);
    }

    @Property
    void groupedFormatsRoundTrip(@ForAll @LongRange(min = -LIMIT, max = LIMIT) long minor) {
        assertThat(MoneyParse.parseMinor(grouped(minor, false))).isEqualTo(minor);
        assertThat(MoneyParse.parseMinor(grouped(minor, true))).isEqualTo(minor);
    }

    @Property
    void moreThanTwoDecimalsIsAlwaysRejected(
            @ForAll @LongRange(min = -1_000_000_000L, max = 1_000_000_000L) long major,
            @ForAll @IntRange(min = 0, max = 999) int thousandths) {
        String sign = major < 0 ? "-" : "";
        String input = String.format(Locale.US, "%s%d.%03d", sign, Math.abs(major), thousandths);

        assertThatThrownBy(() -> MoneyParse.parseMinor(input)).isInstanceOf(ArithmeticException.class);
    }

    @Property
    void arbitraryInputOnlyThrowsDocumentedTypes(@ForAll @StringLength(24) String input) {
        try {
            MoneyParse.parseMinor(input);
        } catch (IllegalArgumentException | ArithmeticException documented) {
            // NumberFormatException extends IllegalArgumentException; both are
            // documented rejections. Any other exception type fails the property.
        }
    }

    private static String plainDecimal(long minor, char separator) {
        long abs = Math.abs(minor);
        long cents = abs % 100;
        return (minor < 0 ? "-" : "") + (abs / 100) + separator + (cents < 10 ? "0" : "") + cents;
    }

    private static String grouped(long minor, boolean european) {
        long abs = Math.abs(minor);
        String major = String.format(Locale.US, "%,d", abs / 100);
        long cents = abs % 100;
        String centsPart = (cents < 10 ? "0" : "") + cents;
        String sign = minor < 0 ? "-" : "";
        if (european) {
            return sign + major.replace(',', '.') + "," + centsPart;
        }
        return sign + major + "." + centsPart;
    }
}
