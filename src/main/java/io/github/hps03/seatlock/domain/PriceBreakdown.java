package io.github.hps03.seatlock.domain;

public record PriceBreakdown(long basePaise, long feePaise, long totalPaise) {
    public PriceBreakdown {
        if (basePaise < 0 || feePaise < 0 || totalPaise != Math.addExact(basePaise, feePaise)) {
            throw new IllegalArgumentException("Invalid booking price");
        }
    }

    public boolean accepts(Long expectedTotal) {
        return expectedTotal == null ? feePaise == 0 : totalPaise == expectedTotal;
    }
}
