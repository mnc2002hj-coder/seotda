package com.seotda.godhand.betting;

import java.util.ArrayList;
import java.util.List;

/** 금액을 카지노 칩 단위로 쪼갠다. 칩 시각화에 사용한다. */
public final class ChipCalculator {

    public static final long[] DENOMINATIONS = {500000L, 100000L, 50000L, 10000L, 5000L, 1000L};

    private ChipCalculator() {
    }

    /** 각 원소는 {칩 액면가, 개수}. 액면가가 큰 순서. 1,000원 미만 단수는 버린다. */
    public static List<long[]> breakdown(long amount) {
        List<long[]> out = new ArrayList<>();
        long rest = Math.max(0, amount);
        for (long d : DENOMINATIONS) {
            long count = rest / d;
            if (count > 0) {
                out.add(new long[]{d, count});
                rest -= count * d;
            }
        }
        return out;
    }
}
