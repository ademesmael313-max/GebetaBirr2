package com.gebetabirr.ethiopia.data.sms

import com.gebetabirr.ethiopia.data.local.datastore.UserPreferences
import com.gebetabirr.ethiopia.domain.model.BankAccount
import com.gebetabirr.ethiopia.domain.model.BankTransaction
import com.gebetabirr.ethiopia.domain.model.TransactionType
import com.gebetabirr.ethiopia.domain.repository.FinanceRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DemoSmsSeeder @Inject constructor(
    private val repository: FinanceRepository,
    private val prefs: UserPreferences
) {
    /**
     * Loads the built-in sample data. Returns false (and leaves the database untouched) when
     * real SMS data is already present, so demo rows can never inflate a real balance.
     */
    suspend fun seedDemoData(): Boolean {
        val demoLoaded = prefs.isDemoDataLoaded()
        if (!demoLoaded && repository.getAccountCount() > 0) return false
        // Re-seeding replaces the previous demo data instead of stacking duplicates on top.
        if (demoLoaded) repository.deleteAllData()

        val now = System.currentTimeMillis()
        val hour = 3_600_000L
        val day = 86_400_000L

        val accounts = listOf(
            BankAccount(bankCode = "CBE", accountMask = "****4521", balance = 45600.00, lastUpdated = now - hour),
            BankAccount(bankCode = "CBE", accountMask = "****8832", balance = 12350.75, lastUpdated = now - 2 * hour),
            BankAccount(bankCode = "BOA", accountMask = "****7712", balance = 28900.50, lastUpdated = now - 3 * hour),
            BankAccount(bankCode = "AWASH", accountMask = "****3390", balance = 15200.00, lastUpdated = now - 5 * hour),
            BankAccount(bankCode = "DASHEN", accountMask = "****6654", balance = 8750.25, lastUpdated = now - day),
            BankAccount(bankCode = "COOP", accountMask = "****2201", balance = 34100.00, lastUpdated = now - day),
            BankAccount(bankCode = "ZEMEN", accountMask = "****9987", balance = 67500.00, lastUpdated = now - 2 * day),
            BankAccount(bankCode = "HIBRET", accountMask = "****1145", balance = 5400.00, lastUpdated = now - 2 * day),
            BankAccount(bankCode = "NIB", accountMask = "****5567", balance = 19800.00, lastUpdated = now - 3 * day),
            BankAccount(bankCode = "WEGAGEN", accountMask = "****3344", balance = 7200.50, lastUpdated = now - 3 * day),
            BankAccount(bankCode = "ABAY", accountMask = "****7788", balance = 11250.00, lastUpdated = now - 4 * day),
            BankAccount(bankCode = "AMHARA", accountMask = "****4455", balance = 22000.00, lastUpdated = now - 4 * day),
            BankAccount(bankCode = "BUNNA", accountMask = "****6611", balance = 3500.00, lastUpdated = now - 5 * day),
            BankAccount(bankCode = "TELEBIRR", accountMask = "****0912", balance = 4320.50, lastUpdated = now - hour),
            BankAccount(bankCode = "MPESA", accountMask = "****7743", balance = 2150.00, lastUpdated = now - 6 * hour),
            BankAccount(bankCode = "CBEBIRR", accountMask = "****3356", balance = 890.25, lastUpdated = now - day),
            BankAccount(bankCode = "AMOLE", accountMask = "****5590", balance = 1200.00, lastUpdated = now - 2 * day),
            BankAccount(bankCode = "KACHA", accountMask = "****8821", balance = 650.00, lastUpdated = now - 3 * day),
            BankAccount(bankCode = "HELLOCASH", accountMask = "****1178", balance = 430.75, lastUpdated = now - 4 * day)
        )

        for (account in accounts) {
            repository.upsertAccount(account)
        }

        val transactions = listOf(
            BankTransaction(bankCode = "CBE", accountMask = "****4521", type = TransactionType.CREDIT,
                amount = 15000.0, description = "Salary credited to your account", timestamp = now - hour,
                smsBody = "Your account ****4521 has been credited with ETB 15,000.00. Available balance: ETB 45,600.00",
                runningBalance = 45600.0),
            BankTransaction(bankCode = "CBE", accountMask = "****4521", type = TransactionType.DEBIT,
                amount = 2500.0, description = "Transfer to BOA", timestamp = now - 4 * hour,
                smsBody = "Your account ****4521 has been debited by ETB 2,500.00. New Balance: ETB 30,600.00",
                runningBalance = 30600.0),
            BankTransaction(bankCode = "CBE", accountMask = "****8832", type = TransactionType.CREDIT,
                amount = 5000.0, description = "Received from ****9987", timestamp = now - 2 * hour,
                smsBody = "You have received ETB 5,000.00 from ****9987. Balance: ETB 12,350.75",
                runningBalance = 12350.75),
            BankTransaction(bankCode = "BOA", accountMask = "****7712", type = TransactionType.CREDIT,
                amount = 8000.0, description = "Deposit at branch", timestamp = now - 3 * hour,
                smsBody = "Dear Customer, Birr 8,000.00 has been deposited to your account ****7712. New Balance: Birr 28,900.50",
                runningBalance = 28900.50),
            BankTransaction(bankCode = "BOA", accountMask = "****7712", type = TransactionType.DEBIT,
                amount = 1200.0, description = "Payment to Ethio Telecom", timestamp = now - day,
                smsBody = "Your account ****7712 debited Birr 1,200.00 for payment of Ethio Telecom. Bal: Birr 20,900.50",
                runningBalance = 20900.50),
            BankTransaction(bankCode = "AWASH", accountMask = "****3390", type = TransactionType.DEBIT,
                amount = 3500.0, description = "ATM Withdrawal", timestamp = now - 5 * hour,
                smsBody = "Acct ****3390 withdrawn ETB 3,500.00 at ATM Bole. Available Bal: ETB 15,200.00",
                runningBalance = 15200.0),
            BankTransaction(bankCode = "DASHEN", accountMask = "****6654", type = TransactionType.CREDIT,
                amount = 10000.0, description = "Freelance payment received", timestamp = now - day,
                smsBody = "Your Dashen account ****6654 credited with ETB 10,000.00. Current balance: ETB 8,750.25",
                runningBalance = 8750.25),
            BankTransaction(bankCode = "ZEMEN", accountMask = "****9987", type = TransactionType.DEBIT,
                amount = 5000.0, description = "Transfer to CBE", timestamp = now - 2 * day,
                smsBody = "Zemen Bank: ETB 5,000.00 transferred from ****9987 to CBE. Bal: ETB 67,500.00",
                runningBalance = 67500.0),
            BankTransaction(bankCode = "TELEBIRR", accountMask = "****0912", type = TransactionType.CREDIT,
                amount = 2000.0, description = "Received from ****7743", timestamp = now - hour,
                smsBody = "Your telebirr wallet has received ETB 2,000.00 from 0911774300. Wallet balance is ETB 4,320.50",
                runningBalance = 4320.50),
            BankTransaction(bankCode = "TELEBIRR", accountMask = "****0912", type = TransactionType.DEBIT,
                amount = 500.0, description = "Airtime purchase", timestamp = now - 3 * hour,
                smsBody = "Your telebirr wallet debited ETB 500.00 for airtime purchase. Balance: ETB 2,320.50",
                runningBalance = 2320.50),
            BankTransaction(bankCode = "MPESA", accountMask = "****7743", type = TransactionType.CREDIT,
                amount = 3000.0, description = "Received from 0922123456", timestamp = now - 6 * hour,
                smsBody = "M-PESA: You received KES equivalent ETB 3,000.00 from 0922123456. New balance ETB 2,150.00",
                runningBalance = 2150.0),
            BankTransaction(bankCode = "COOP", accountMask = "****2201", type = TransactionType.CREDIT,
                amount = 20000.0, description = "Loan disbursement", timestamp = now - day,
                smsBody = "Coopbank: Your account ****2201 credited with ETB 20,000.00. Avail. Balance: ETB 34,100.00",
                runningBalance = 34100.0),
            BankTransaction(bankCode = "AMHARA", accountMask = "****4455", type = TransactionType.DEBIT,
                amount = 4500.0, description = "Rent payment", timestamp = now - 4 * day,
                smsBody = "Amhara Bank: ETB 4,500.00 debited from ****4455 for rent payment. Bal: ETB 22,000.00",
                runningBalance = 22000.0),
            BankTransaction(bankCode = "NIB", accountMask = "****5567", type = TransactionType.CREDIT,
                amount = 7500.0, description = "Business income", timestamp = now - 3 * day,
                smsBody = "Nib Intl Bank: Your acct ****5567 received ETB 7,500.00. Current Bal: ETB 19,800.00",
                runningBalance = 19800.0),
            BankTransaction(bankCode = "CBEBIRR", accountMask = "****3356", type = TransactionType.DEBIT,
                amount = 150.0, description = "Utility bill payment", timestamp = now - day,
                smsBody = "CBE Birr: ETB 150.00 paid for EELPA bill. Wallet balance: ETB 890.25",
                runningBalance = 890.25),
            BankTransaction(bankCode = "KACHA", accountMask = "****8821", type = TransactionType.CREDIT,
                amount = 1000.0, description = "Received from ****1178", timestamp = now - 3 * day,
                smsBody = "Kacha: You received ETB 1,000.00. Current wallet balance: ETB 650.00",
                runningBalance = 650.0),
            BankTransaction(bankCode = "ABAY", accountMask = "****7788", type = TransactionType.CREDIT,
                amount = 6000.0, description = "Salary deposit", timestamp = now - 4 * day,
                smsBody = "Abay Bank: Account ****7788 credited ETB 6,000.00. Available balance: ETB 11,250.00",
                runningBalance = 11250.0),
            BankTransaction(bankCode = "BUNNA", accountMask = "****6611", type = TransactionType.DEBIT,
                amount = 800.0, description = "Coffee shop payment", timestamp = now - 5 * day,
                smsBody = "Bunna Bank: ETB 800.00 debited from ****6611. Balance: ETB 3,500.00",
                runningBalance = 3500.0),
            BankTransaction(bankCode = "HIBRET", accountMask = "****1145", type = TransactionType.CREDIT,
                amount = 2000.0, description = "Transfer received", timestamp = now - 2 * day,
                smsBody = "Hibret Bank: Your account ****1145 received ETB 2,000.00. New balance: ETB 5,400.00",
                runningBalance = 5400.0),
            BankTransaction(bankCode = "HELLOCASH", accountMask = "****1178", type = TransactionType.DEBIT,
                amount = 200.0, description = "Mobile airtime", timestamp = now - 4 * day,
                smsBody = "HelloCash: ETB 200.00 sent for airtime. Balance: ETB 430.75",
                runningBalance = 430.75)
        )

        for (tx in transactions) {
            repository.insertTransaction(tx)
        }

        prefs.setDemoDataLoaded(true)
        return true
    }

    companion object {
        /** Every account the sample data above creates — used to recognise a demo-only database. */
        private val DEMO_ACCOUNT_KEYS: Set<Pair<String, String>> = setOf(
            "CBE" to "****4521", "CBE" to "****8832", "BOA" to "****7712",
            "AWASH" to "****3390", "DASHEN" to "****6654", "COOP" to "****2201",
            "ZEMEN" to "****9987", "HIBRET" to "****1145", "NIB" to "****5567",
            "WEGAGEN" to "****3344", "ABAY" to "****7788", "AMHARA" to "****4455",
            "BUNNA" to "****6611", "TELEBIRR" to "****0912", "MPESA" to "****7743",
            "CBEBIRR" to "****3356", "AMOLE" to "****5590", "KACHA" to "****8821",
            "HELLOCASH" to "****1178"
        )

        /**
         * True when the database holds nothing but the built-in samples — the state left behind
         * by versions that seeded demo rows without recording it.
         */
        fun isDemoOnly(accounts: List<BankAccount>): Boolean =
            accounts.isNotEmpty() && accounts.all { (it.bankCode to it.accountMask) in DEMO_ACCOUNT_KEYS }
    }
}