import com.oneplus.countdownwidget.CountdownFormatter;

import java.time.LocalDate;

/**
 * 纯 Java 单元测试，校验倒计时、当天、已过去及闰年跨年等边界场景。
 */
public class CountdownFormatterTest {

    private static int passed = 0;

    public static void main(String[] args) {
        // 未来多天（跨年）
        CountdownFormatter.Result r1 = CountdownFormatter.format(
                LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 1));
        assertEq(12L, r1.daysDiff, "2026-12-20 -> 2027-01-01 diff");
        assertEq(CountdownFormatter.Status.UPCOMING, r1.status, "upcoming status");
        assertEq("还有", r1.statusLabel, "upcoming label");
        assertEq("12", r1.valueText, "upcoming value");
        assertEq("天", r1.unitText, "upcoming unit");
        assertEq("2027-01-01", r1.dateText, "date text");

        // 明天
        CountdownFormatter.Result r2 = CountdownFormatter.format(
                LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1));
        assertEq(1L, r2.daysDiff, "tomorrow diff");
        assertEq("1", r2.valueText, "tomorrow value");

        // 当天
        CountdownFormatter.Result r3 = CountdownFormatter.format(
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 1));
        assertEq(0L, r3.daysDiff, "today diff");
        assertEq(CountdownFormatter.Status.TODAY, r3.status, "today status");
        assertEq("就是今天", r3.statusLabel, "today label");
        assertEq("今天", r3.valueText, "today value");
        assertEq("", r3.unitText, "today unit empty");

        // 昨天（已过去 1 天）
        CountdownFormatter.Result r4 = CountdownFormatter.format(
                LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 1));
        assertEq(-1L, r4.daysDiff, "yesterday diff");
        assertEq(CountdownFormatter.Status.PAST, r4.status, "past status");
        assertEq("已过去", r4.statusLabel, "past label");
        assertEq("1", r4.valueText, "past value");
        assertEq("天", r4.unitText, "past unit");

        // 闰年：2028-02-28 -> 2028-03-01 相差 2 天
        long leapDiff = CountdownFormatter.daysBetween(
                LocalDate.of(2028, 2, 28), LocalDate.of(2028, 3, 1));
        assertEq(2L, leapDiff, "leap year diff");

        // 跨两年（含闰年 2028）
        long twoYearDiff = CountdownFormatter.daysBetween(
                LocalDate.of(2026, 12, 20), LocalDate.of(2028, 12, 20));
        assertEq(731L, twoYearDiff, "two year with leap diff");

        // 非法日期回退
        LocalDate fallback = LocalDate.of(2027, 1, 1);
        assertEq(fallback, CountdownFormatter.parseDate("bad-date", fallback), "invalid parse fallback");
        assertEq(fallback, CountdownFormatter.parseDate("", fallback), "empty parse fallback");

        System.out.println("ALL TESTS PASSED (" + passed + " assertions)");
    }

    private static void assertEq(Object expected, Object actual, String name) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(name + ": expected=" + expected + ", actual=" + actual);
        }
        passed++;
    }
}
