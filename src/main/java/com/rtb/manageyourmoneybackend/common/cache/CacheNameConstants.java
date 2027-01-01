package com.rtb.manageyourmoneybackend.common.cache;

import java.util.Set;

public final class CacheNameConstants {
    private CacheNameConstants() {}

    // User
    public static final String USER = "user";

    // Expense Category caches
    public static final String EXPENSE_CATEGORY_BY_ID = "expenseCategoryById";
    public static final String EXPENSE_CATEGORY_LIST  = "expenseCategoryList";

    // Expense caches
    public static final String EXPENSE_BY_ID       = "expenseById";
    public static final String EXPENSE_LIST        = "expenseList";
    public static final String EXPENSE_AGGREGATES  = "expenseAggregates";
    public static final String EXPENSE_PAYMENT_METHODS = "expensePaymentMethods";
    public static final String EXPENSE_DISTINCT_SPENT_ON =  "expenseDistinctSpentOn";
    public static final String PAYMENT_METHODS_FIRESTORE = "paymentMethodsFiresStore";

    // Unsplash
    public static final String UNSPLASH_SEARCH_RESULT = "unsplashSearchResult";

    // Firebase UID
    public static final String UID = "uid";

    // Renters
    public static final String PROPERTIES_LIST = "propertiesList";
    public static final String PROPERTIES_BY_ID = "propertiesById";
    public static final String RENTERS_LIST = "rentersList";
    public static final String RENTERS_BY_ID = "renterById";
    public static final String RENTER_PAYMENT_LIST = "renterPaymentList";
    public static final String RENTER_PAYMENT_ID = "renterPaymentId";

    // Recurring bills
    public static final String RECURRING_BILL_BY_ID    = "recurringBillById";
    public static final String RECURRING_BILL_LIST     = "recurringBillList";
    public static final String RECURRING_BILL_SUMMARY  = "recurringBillSummary";
    public static final String RECURRING_UPCOMING      = "recurringUpcoming";

    // Recurring bill occurrences
    public static final String RECURRING_OCCURRENCE_BY_ID = "recurringOccurrenceById";
    public static final String RECURRING_OCCURRENCE_LIST  = "recurringOccurrenceList";

    // Reminders
    public static final String REMINDER_ACTIVE    = "reminderActive";
    public static final String REMINDER_COUNT     = "reminderCount";
    public static final String REMINDER_SCHEDULED = "reminderScheduled";

    /**
     * Every recurring-bill / occurrence / reminder cache. Evict this set on any
     * mutation inside the recurring feature (bill create/update/pause/resume/archive,
     * occurrence pay/skip/reopen/adjust, reminder dismiss/snooze/create/delete).
     */
    public static final String[] RECURRING_USER_CACHES = {
            RECURRING_BILL_BY_ID,
            RECURRING_BILL_LIST,
            RECURRING_BILL_SUMMARY,
            RECURRING_UPCOMING,
            RECURRING_OCCURRENCE_BY_ID,
            RECURRING_OCCURRENCE_LIST,
            REMINDER_ACTIVE,
            REMINDER_COUNT,
            REMINDER_SCHEDULED
    };

    /** Used to validate YAML config at startup. Keep in sync with the fields above. */
    public static final Set<String> ALL = Set.of(
            USER,
            EXPENSE_CATEGORY_BY_ID,
            EXPENSE_CATEGORY_LIST,
            EXPENSE_BY_ID,
            EXPENSE_LIST,
            EXPENSE_AGGREGATES,
            EXPENSE_PAYMENT_METHODS,
            EXPENSE_DISTINCT_SPENT_ON,
            PAYMENT_METHODS_FIRESTORE,
            UNSPLASH_SEARCH_RESULT,
            UID,
            PROPERTIES_LIST,
            PROPERTIES_BY_ID,
            RENTERS_LIST,
            RENTERS_BY_ID,
            RENTER_PAYMENT_LIST,
            RENTER_PAYMENT_ID,
            RECURRING_BILL_BY_ID,
            RECURRING_BILL_LIST,
            RECURRING_BILL_SUMMARY,
            RECURRING_UPCOMING,
            RECURRING_OCCURRENCE_BY_ID,
            RECURRING_OCCURRENCE_LIST,
            REMINDER_ACTIVE,
            REMINDER_COUNT,
            REMINDER_SCHEDULED
    );
}