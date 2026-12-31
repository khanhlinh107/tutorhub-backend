package com.tutorhub.tuition;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutorhub.studyclass.entity.Discount;
import com.tutorhub.studyclass.entity.DiscountType;
import com.tutorhub.tuition.entity.ExcusedAbsenceRule;
import com.tutorhub.tuition.entity.FeeTerms;
import com.tutorhub.tuition.entity.FeeType;
import com.tutorhub.tuition.service.Tuition;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The formula of docs/design/tuition.md; InvoiceTests runs the same examples through the API. */
class TuitionTests {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            # case                    | fee type    | price   | N  | B  | discount | value  | tuition | reduction | net
            example 1                 | MONTHLY     | 800000  | 8  | 5  | NONE     | 0      | 500000  | 0         | 500000
            example 2                 | MONTHLY     | 1000000 | 13 | 12 | NONE     | 0      | 923000  | 0         | 923000
            example 2, nothing off    | MONTHLY     | 1000000 | 13 | 13 | NONE     | 0      | 1000000 | 0         | 1000000
            example 3                 | PER_SESSION | 120000  | 8  | 8  | NONE     | 0      | 960000  | 0         | 960000
            example 4                 | PER_SESSION | 120000  | 8  | 7  | PERCENT  | 10     | 840000  | 84000     | 756000
            example 5, first month    | MONTHLY     | 900000  | 9  | 8  | NONE     | 0      | 800000  | 0         | 800000
            example 5, second month   | MONTHLY     | 990000  | 9  | 9  | NONE     | 0      | 990000  | 0         | 990000
            500 VND goes up           | MONTHLY     | 1000    | 2  | 1  | NONE     | 0      | 1000    | 0         | 1000
            499 VND goes down         | MONTHLY     | 499000  | 1000 | 1 | NONE    | 0      | 0       | 0         | 0
            the discount is rounded   | PER_SESSION | 125000  | 1  | 1  | PERCENT  | 3      | 125000  | 4000      | 121000
            free of charge            | MONTHLY     | 800000  | 8  | 8  | PERCENT  | 100    | 800000  | 800000    | 0
            fixed discount            | MONTHLY     | 800000  | 8  | 8  | AMOUNT   | 150000 | 800000  | 150000    | 650000
            never below zero          | PER_SESSION | 120000  | 8  | 1  | AMOUNT   | 200000 | 120000  | 120000    | 0
            no lesson, by month       | MONTHLY     | 800000  | 0  | 0  | AMOUNT   | 150000 | 0       | 0         | 0
            no lesson, by lesson      | PER_SESSION | 120000  | 0  | 0  | NONE     | 0      | 0       | 0         | 0
            """)
    void charge(String name, FeeType type, BigDecimal price, int lessons, int charged, DiscountType discount,
            BigDecimal value, BigDecimal tuition, BigDecimal reduction, BigDecimal net) {
        Tuition.Charge charge = Tuition.charge(new FeeTerms(type, price, ExcusedAbsenceRule.DEDUCT), lessons, charged,
                new Discount(discount, value));
        assertThat(charge.tuition()).isEqualByComparingTo(tuition);
        assertThat(charge.discount()).isEqualByComparingTo(reduction);
        assertThat(charge.net()).isEqualByComparingTo(net);
    }

    @ParameterizedTest
    @CsvSource({
            "990000, 100000, 100000", // example 5: the lesson was made up in the next month
            "990000, -100000, -100000",
            "120000, -500000, -120000", // the invoice stops at zero, the rest waits
            "0, -500000, 0",
            "0, 100000, 100000",
            "100000, -300000 50000, -150000 50000", // what is owed first makes room for what is given back
            "100000, -80000 -50000, -80000 -20000"
    })
    void corrections(BigDecimal net, String corrections, String fitting) {
        assertThat(Tuition.fit(net, amounts(corrections))).usingElementComparator(BigDecimal::compareTo)
                .isEqualTo(amounts(fitting));
    }

    private static List<BigDecimal> amounts(String text) {
        return Arrays.stream(text.split(" ")).map(BigDecimal::new).toList();
    }
}
