package com.example.mandiledger.core.db

import androidx.room.TypeConverter

class MandiLedgerConverters {
    @TypeConverter
    fun partyTypeToString(value: PartyType): String = value.name

    @TypeConverter
    fun stringToPartyType(value: String): PartyType = enumValueOf(value)

    @TypeConverter
    fun partySegmentToString(value: PartySegment): String = value.name

    @TypeConverter
    fun stringToPartySegment(value: String): PartySegment = enumValueOf(value)

    @TypeConverter
    fun productNameToString(value: ProductName): String = value.name

    @TypeConverter
    fun stringToProductName(value: String): ProductName = enumValueOf(value)

    @TypeConverter
    fun paymentModeToString(value: PaymentMode): String = value.name

    @TypeConverter
    fun stringToPaymentMode(value: String): PaymentMode = enumValueOf(value)

    @TypeConverter
    fun paymentDirectionToString(value: PaymentDirection): String = value.name

    @TypeConverter
    fun stringToPaymentDirection(value: String): PaymentDirection = enumValueOf(value)

    @TypeConverter
    fun expenseCategoryToString(value: ExpenseCategory): String = value.name

    @TypeConverter
    fun stringToExpenseCategory(value: String): ExpenseCategory = enumValueOf(value)

    @TypeConverter
    fun eventTypeToString(value: EventType): String = value.name

    @TypeConverter
    fun stringToEventType(value: String): EventType = enumValueOf(value)
}
