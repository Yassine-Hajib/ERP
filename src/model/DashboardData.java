package model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DashboardData(
        SalesTotals sales, List<Point> trend, List<Point> activity,
        List<Point> products, List<Point> customers, Long activeProducts) {
    public record SalesTotals(long count, BigDecimal payable, BigDecimal paid, BigDecimal due) {}
    public record Point(String label, BigDecimal value) {}
    public record Currency(String code) {
        @Override public String toString() { return code == null ? "Sans devise" : code; }
    }
    public record Filter(LocalDate from, LocalDate to, Currency currency) {
        public Filter {
            if ((from == null) != (to == null) || (from != null && (from.isAfter(to)
                    || from.getYear() < 1900 || to.getYear() > 9998)))
                throw new IllegalArgumentException("Sélectionnez une période valide.");
        }
        public String bucket() {
            if (from == null || java.time.temporal.ChronoUnit.DAYS.between(from, to) > 1095) return "YYYY";
            return java.time.temporal.ChronoUnit.DAYS.between(from, to) > 62 ? "MM" : "DD";
        }
    }
}
