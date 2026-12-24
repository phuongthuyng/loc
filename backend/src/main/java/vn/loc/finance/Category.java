package vn.loc.finance;

import java.util.Arrays;
import java.util.List;

enum Category {
    FOOD, SHOPPING, BILLS, TRANSPORT, HEALTH, ENTERTAINMENT, OTHER,
    /** Money for a person. The customer can move it to another category when it paid for something. */
    TRANSFER,
    /** Taken from a machine and not spent yet. */
    CASH;

    static final List<Category> SPENDING = Arrays.stream(values()).filter(Category::isSpending).toList();

    boolean isSpending() {
        return this != TRANSFER && this != CASH;
    }
}
