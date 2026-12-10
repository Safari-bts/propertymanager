package com.brightsafari.propertymanager.importer;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.brightsafari.propertymanager.domain.PaymentMethod;
import com.brightsafari.propertymanager.domain.PropertyType;
import com.brightsafari.propertymanager.domain.RoomType;
import com.brightsafari.propertymanager.domain.SpaceKind;

class ValuesTest {

    @Test
    void readsAmountsTheWayLandlordsWriteThem() {
        assertThat(Values.money("450,000")).isEqualByComparingTo("450000");
        assertThat(Values.money("TZS 450 000")).isEqualByComparingTo("450000");
        assertThat(Values.money("Tsh. 1,200,000/=")).isEqualByComparingTo("1200000");
        assertThat(Values.money("450000.00")).isEqualByComparingTo("450000");
        assertThat(Values.money("450.000")).isEqualByComparingTo("450000");
        assertThat(Values.money("450k")).isEqualByComparingTo("450000");
        assertThat(Values.money("1.2M")).isEqualByComparingTo("1200000");
        assertThat(Values.money("1,2 milioni")).isEqualByComparingTo("1200000");
        assertThat(Values.money("elfu")).isNull();
        assertThat(Values.money("about half")).isNull();
        assertThat(Values.money("")).isNull();
    }

    @Test
    void readsDatesDayFirstAndInWords() {
        LocalDate d = LocalDate.of(2026, 12, 5);
        assertThat(Values.date("2026-12-05")).isEqualTo(d);
        assertThat(Values.date("5/12/2026")).isEqualTo(d);
        assertThat(Values.date("05-12-26")).isEqualTo(d);
        assertThat(Values.date("5.12.2026")).isEqualTo(d);
        assertThat(Values.date("5 Dec 2026")).isEqualTo(d);
        assertThat(Values.date("5th December 2026")).isEqualTo(d);
        assertThat(Values.date("tarehe 5 Desemba 2026")).isEqualTo(d);
        assertThat(Values.date("December 5, 2026")).isEqualTo(d);
        assertThat(Values.date("Desemba 2026")).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(Values.date("31/02/2026")).isNull();
        assertThat(Values.date("soon")).isNull();
    }

    @Test
    void readsChoicesInEnglishAndKiswahili() {
        assertThat(Values.propertyType("Fremu za biashara")).isEqualTo(PropertyType.COMMERCIAL);
        assertThat(Values.propertyType("Nyumba ya kupanga (vyumba)")).isEqualTo(PropertyType.APARTMENT);
        assertThat(Values.propertyType("Nyumba nzima")).isEqualTo(PropertyType.HOUSE);
        assertThat(Values.propertyType("Whole house")).isEqualTo(PropertyType.HOUSE);
        assertThat(Values.propertyType("Plaza")).isEqualTo(PropertyType.COMMERCIAL);
        assertThat(Values.propertyType("MIXED")).isEqualTo(PropertyType.MIXED);
        assertThat(Values.propertyType("Land (plots)")).isEqualTo(PropertyType.LAND);
        assertThat(Values.propertyType("Kiwanja / shamba")).isEqualTo(PropertyType.LAND);
        assertThat(Values.spaceKind("Kiwanja")).isEqualTo(com.brightsafari.propertymanager.domain.SpaceKind.PLOT);

        assertThat(Values.roomType("Chumba na sebule")).isEqualTo(RoomType.ROOM_SITTING);
        assertThat(Values.roomType("Master (self-contained)")).isEqualTo(RoomType.SELF_CONTAINED);
        assertThat(Values.roomType("chumba singo")).isEqualTo(RoomType.SINGLE);
        assertThat(Values.roomType("Fleti")).isEqualTo(RoomType.FLAT);
        assertThat(Values.spaceKind("Fremu")).isEqualTo(SpaceKind.FRAME);
        assertThat(Values.spaceKind("Single room")).isEqualTo(SpaceKind.ROOM);

        assertThat(Values.method("Tigo Pesa")).isEqualTo(PaymentMethod.TIGOPESA);
        assertThat(Values.method("Mixx by Yas")).isEqualTo(PaymentMethod.TIGOPESA);
        assertThat(Values.method("m-pesa")).isEqualTo(PaymentMethod.MPESA);
        assertThat(Values.method("CRDB")).isEqualTo(PaymentMethod.BANK);
        assertThat(Values.method("Taslimu")).isEqualTo(PaymentMethod.CASH);

        assertThat(Values.cycle("kila mwezi")).isEqualTo(1);
        assertThat(Values.cycle("Quarterly")).isEqualTo(3);
        assertThat(Values.cycle("miezi 6")).isEqualTo(6);
        assertThat(Values.cycle("1 year")).isEqualTo(12);
        assertThat(Values.cycle("kila mwaka")).isEqualTo(12);
        assertThat(Values.cycle("every 2 months")).isNull();

        assertThat(Values.language("Kiswahili")).isEqualTo("sw");
        assertThat(Values.language("English")).isEqualTo("en");
    }

    @Test
    void restoresPhoneNumbersExcelBroke() {
        assertThat(Values.phone("712345678")).isEqualTo("0712345678");
        assertThat(Values.phone("255712345678")).isEqualTo("+255712345678");
        assertThat(Values.phone("0712-345-678")).isEqualTo("0712 345 678");
        assertThat(Values.phoneKey("+255 712 345 678")).isEqualTo(Values.phoneKey("0712345678"));
    }

    @Test
    void amountsHaveNoNeedlessDecimals() {
        assertThat(Values.money("150000").toPlainString()).isEqualTo("150000");
        assertThat(Values.money("1.5k")).isEqualTo(new BigDecimal("1500"));
    }
}
