package com.example.domain

/**
 * Bilingual localization helper (English + Bangla) for Smart Shop ERP.
 */
object ErpStrings {
    fun tr(lang: AppLanguage, en: String, bn: String): String =
        if (lang == AppLanguage.BN) bn else en

    fun navHome(lang: AppLanguage) = tr(lang, "Home", "হোম")
    fun navSales(lang: AppLanguage) = tr(lang, "Sales", "বিক্রয়")
    fun navPurchase(lang: AppLanguage) = tr(lang, "Purchase", "ক্রয়")
    fun navInventory(lang: AppLanguage) = tr(lang, "Inventory", "মজুদ")
    fun navMore(lang: AppLanguage) = tr(lang, "More", "আরও")

    fun appTitle(lang: AppLanguage) = tr(lang, "Smart Shop ERP", "স্মার্ট শপ ইআরপি")
    fun kpiSales(lang: AppLanguage) = tr(lang, "Sales", "বিক্রয়")
    fun kpiPurchase(lang: AppLanguage) = tr(lang, "Purchase", "ক্রয়")
    fun kpiExpenses(lang: AppLanguage) = tr(lang, "Expenses", "ব্যয়")
    fun kpiCollections(lang: AppLanguage) = tr(lang, "Collections", "আদায়")
    fun kpiPayments(lang: AppLanguage) = tr(lang, "Payments", "পরিশোধ")
    fun kpiCashBalance(lang: AppLanguage) = tr(lang, "Cash Balance", "নগদ স্থিতি")
    fun kpiBankBalance(lang: AppLanguage) = tr(lang, "Bank & MFS", "ব্যাংক ও এমএফএস")
    fun kpiReceivables(lang: AppLanguage) = tr(lang, "Receivables", "পাওনা")
    fun kpiPayables(lang: AppLanguage) = tr(lang, "Payables", "দেনা")
    fun kpiInventoryValue(lang: AppLanguage) = tr(lang, "Inventory Value", "মজুদ মূল্য")
    fun kpiLowStock(lang: AppLanguage) = tr(lang, "Low Stock", "কম মজুদ")
    fun kpiGrossProfit(lang: AppLanguage) = tr(lang, "Gross Profit", "মোট মুনাফা")

    fun accounting(lang: AppLanguage) = tr(lang, "Accounting", "হিসাবরক্ষণ")
    fun expenses(lang: AppLanguage) = tr(lang, "Expenses", "ব্যয় ব্যবস্থাপনা")
    fun reports(lang: AppLanguage) = tr(lang, "Reports & Analytics", "রিপোর্ট ও বিশ্লেষণ")
    fun inventoryMovement(lang: AppLanguage) = tr(lang, "Inventory Movement", "মজুদ মুভমেন্ট")
    fun stockReport(lang: AppLanguage) = tr(lang, "Stock Report", "স্টক রিপোর্ট")
    fun customers(lang: AppLanguage) = tr(lang, "Customers", "ক্রেতা তালিকা")
    fun vendors(lang: AppLanguage) = tr(lang, "Vendors", "সরবরাহকারী")
    fun shopCreation(lang: AppLanguage) = tr(lang, "Shop Creation & Branches", "শপ তৈরি ও শাখা")
    fun userAccess(lang: AppLanguage) = tr(lang, "User Access & Permissions", "ইউজার অ্যাক্সেস ও অনুমতি")
    fun settings(lang: AppLanguage) = tr(lang, "App Settings & Account", "অ্যাপ সেটিংস ও অ্যাকাউন্ট")
}
