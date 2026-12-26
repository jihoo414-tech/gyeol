package com.gyeol.shop.product;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** S, M, L 같은 글자 사이즈를 작은 것부터, 그다음 숫자 사이즈, 나머지는 이름순으로 놓습니다. */
enum SizeOrder implements Comparator<String> {
    INSTANCE;

    private static final List<String> LETTERS = List.of("XXS", "XS", "S", "M", "L", "XL", "XXL", "2XL", "XXXL", "3XL");

    private static final Comparator<String> ORDER = Comparator.comparingInt(SizeOrder::group)
            .thenComparingInt(SizeOrder::rank)
            .thenComparing(Comparator.naturalOrder());

    @Override
    public int compare(String a, String b) {
        return ORDER.compare(a, b);
    }

    private static int group(String size) {
        if (letterRank(size) >= 0) {
            return 0;
        }
        return isNumber(size) ? 1 : 2;
    }

    private static int rank(String size) {
        return isNumber(size) ? Integer.parseInt(size) : letterRank(size);
    }

    private static int letterRank(String size) {
        return LETTERS.indexOf(size.toUpperCase(Locale.ROOT));
    }

    private static boolean isNumber(String size) {
        return size.matches("[0-9]{1,9}");
    }
}
