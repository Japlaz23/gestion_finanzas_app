package com.gestionfinanzas.mobile

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.HttpException
import retrofit2.converter.gson.GsonConverterFactory
import java.time.Instant
import java.time.temporal.ChronoUnit

private object SessionAuth {
    @Volatile
    var accessToken: String? = null
}

private val api: FinanceApi = Retrofit.Builder()
    .baseUrl(BuildConfig.API_BASE_URL)
    .client(OkHttpClient.Builder().addInterceptor { chain ->
        val token = SessionAuth.accessToken
        val request = if (token == null) {
            chain.request()
        } else {
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        }
        chain.proceed(request)
    }.build())
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(FinanceApi::class.java)

class MainActivity : ComponentActivity() {
    private lateinit var authView: View
    private lateinit var dashboardView: View
    private lateinit var authError: TextView
    private lateinit var dashboardError: TextView
    private lateinit var authProgress: ProgressBar
    private lateinit var dashboardProgress: ProgressBar
    private lateinit var preferences: android.content.SharedPreferences
    private lateinit var tokenStore: SessionTokenStore
    private var registerMode = false
    private var currentUser: AuthUser? = null
    private var categories: List<Category> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        preferences = getSharedPreferences("finance-session", MODE_PRIVATE)
        tokenStore = SessionTokenStore(this)
        authView = findViewById(R.id.auth_screen)
        dashboardView = findViewById(R.id.dashboard_screen)
        authError = findViewById(R.id.auth_error)
        dashboardError = findViewById(R.id.dashboard_error)
        authProgress = findViewById(R.id.auth_progress)
        dashboardProgress = findViewById(R.id.dashboard_progress)

        findViewById<Button>(R.id.auth_submit).setOnClickListener { authenticate() }
        findViewById<Button>(R.id.auth_toggle).setOnClickListener { toggleAuthMode() }
        findViewById<Button>(R.id.logout_button).setOnClickListener { logout() }
        findViewById<Button>(R.id.add_transaction_button).setOnClickListener { showTransactionDialog() }

        val savedToken = try {
            tokenStore.read()
        } catch (exception: Exception) {
            tokenStore.clear()
            showAuthError("La sesión guardada no se pudo descifrar. Inicia sesión de nuevo.")
            null
        }
        SessionAuth.accessToken = savedToken
        val savedId = preferences.getString("id", null)
        if (savedId == null || savedToken == null) {
            preferences.edit().clear().apply()
            showAuth()
        } else {
            currentUser = AuthUser(
                savedId,
                preferences.getString("name", "").orEmpty(),
                preferences.getString("email", "").orEmpty()
            )
            showDashboard()
        }
    }

    private fun authenticate() {
        val name = findViewById<EditText>(R.id.name_input).text.toString().trim()
        val email = findViewById<EditText>(R.id.email_input).text.toString().trim()
        val password = findViewById<EditText>(R.id.password_input).text.toString()
        if (registerMode && name.isBlank()) {
            showAuthError("Escribe tu nombre")
            return
        }
        if (email.isBlank() || password.isBlank()) {
            showAuthError("Correo y contraseña son obligatorios")
            return
        }

        setAuthLoading(true)
        lifecycleScope.launch {
            try {
                val request = AuthRequest(if (registerMode) name else null, email, password)
                val session = withContext(Dispatchers.IO) {
                    if (registerMode) api.register(request) else api.login(request)
                }
                tokenStore.write(session.accessToken)
                SessionAuth.accessToken = session.accessToken
                val user = session.user
                preferences.edit()
                    .putString("id", user.id)
                    .putString("name", user.name)
                    .putString("email", user.email)
                    .apply()
                currentUser = user
                showDashboard()
            } catch (exception: Exception) {
                showAuthError(exception.message ?: "No se pudo conectar con el servidor")
            } finally {
                setAuthLoading(false)
            }
        }
    }

    private fun toggleAuthMode() {
        registerMode = !registerMode
        findViewById<TextView>(R.id.auth_title).setText(
            if (registerMode) R.string.create_account else R.string.welcome_back
        )
        findViewById<TextView>(R.id.auth_subtitle).setText(
            if (registerMode) R.string.create_account_subtitle else R.string.login_subtitle
        )
        findViewById<EditText>(R.id.name_input).visibility =
            if (registerMode) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.auth_submit).setText(
            if (registerMode) R.string.register else R.string.login
        )
        findViewById<Button>(R.id.auth_toggle).setText(
            if (registerMode) R.string.have_account else R.string.create_account
        )
        authError.text = ""
    }

    private fun showDashboard() {
        val user = currentUser ?: return
        authView.visibility = View.GONE
        dashboardView.visibility = View.VISIBLE
        findViewById<TextView>(R.id.dashboard_title).text = getString(R.string.hello_user, user.name)
        loadDashboard(user)
    }

    private fun loadDashboard(user: AuthUser) {
        setDashboardLoading(true)
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val now = Instant.now()
                    val transactions = api.transactions()
                    val loadedCategories = api.categories()
                    val summary = api.summary(
                        now.minus(30, ChronoUnit.DAYS).toString(),
                        now.toString()
                    )
                    DashboardData(transactions, loadedCategories, summary)
                }
                categories = result.categories
                renderDashboard(result)
            } catch (exception: Exception) {
                if (exception is HttpException && exception.code() == 401) {
                    tokenStore.clear()
                    SessionAuth.accessToken = null
                    preferences.edit().clear().apply()
                    currentUser = null
                    showAuth()
                    showAuthError("La sesión ha caducado. Inicia sesión de nuevo.")
                } else {
                    showDashboardError(exception.message ?: "No se pudieron cargar los datos")
                }
            } finally {
                setDashboardLoading(false)
            }
        }
    }

    private fun renderDashboard(data: DashboardData) {
        findViewById<TextView>(R.id.income_value).text = formatAmount(data.summary.totalIncome)
        findViewById<TextView>(R.id.expense_value).text = formatAmount(data.summary.totalExpenses)
        findViewById<TextView>(R.id.balance_value).text = formatAmount(data.summary.balance)
        val container = findViewById<LinearLayout>(R.id.transactions_container)
        container.removeAllViews()
        data.transactions.take(20).forEach { transaction ->
            val row = layoutInflater.inflate(R.layout.transaction_row, container, false)
            row.findViewById<TextView>(R.id.transaction_description).text =
                transaction.description?.takeIf { it.isNotBlank() } ?: transaction.category
            row.findViewById<TextView>(R.id.transaction_category).text = transaction.category
            row.findViewById<TextView>(R.id.transaction_amount).text =
                "${if (transaction.type == "INCOME") "+" else "-"}${formatAmount(transaction.amount)}"
            row.findViewById<Button>(R.id.delete_transaction).setOnClickListener {
                deleteTransaction(transaction)
            }
            container.addView(row)
        }
        findViewById<TextView>(R.id.empty_transactions).visibility =
            if (data.transactions.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun deleteTransaction(transaction: Transaction) {
        val user = currentUser ?: return
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) { api.deleteTransaction(transaction.id) }
                loadDashboard(user)
            } catch (exception: Exception) {
                showDashboardError(exception.message ?: "No se pudo eliminar el movimiento")
            }
        }
    }

    private fun showTransactionDialog() {
        val dialogView = layoutInflater.inflate(R.layout.transaction_dialog, null)
        val amountInput = dialogView.findViewById<EditText>(R.id.amount_input)
        val categoryInput = dialogView.findViewById<EditText>(R.id.category_input)
        val descriptionInput = dialogView.findViewById<EditText>(R.id.description_input)
        categoryInput.setText(categories.firstOrNull()?.name ?: "Otros")
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.add_transaction)
            .setView(dialogView)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val amount = amountInput.text.toString().toDoubleOrNull()
                if (amount == null || amount <= 0) {
                    amountInput.error = getString(R.string.invalid_amount)
                    return@setOnClickListener
                }
                val type = if (dialogView.findViewById<RadioButton>(R.id.income_radio).isChecked) {
                    "INCOME"
                } else {
                    "EXPENSE"
                }
                createTransaction(
                    type,
                    amount,
                    categoryInput.text.toString().trim().ifBlank { "Otros" },
                    descriptionInput.text.toString().trim()
                )
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun createTransaction(type: String, amount: Double, category: String, description: String) {
        val user = currentUser ?: return
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    api.createTransaction(
                        CreateTransaction(type, amount, category, description, Instant.now().toString())
                    )
                }
                loadDashboard(user)
            } catch (exception: Exception) {
                showDashboardError(exception.message ?: "No se pudo guardar el movimiento")
            }
        }
    }

    private fun logout() {
        tokenStore.clear()
        SessionAuth.accessToken = null
        preferences.edit().clear().apply()
        currentUser = null
        showAuth()
    }

    private fun showAuth() {
        authView.visibility = View.VISIBLE
        dashboardView.visibility = View.GONE
    }

    private fun setAuthLoading(loading: Boolean) {
        authProgress.visibility = if (loading) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.auth_submit).isEnabled = !loading
        findViewById<Button>(R.id.auth_toggle).isEnabled = !loading
    }

    private fun setDashboardLoading(loading: Boolean) {
        dashboardProgress.visibility = if (loading) View.VISIBLE else View.GONE
        findViewById<Button>(R.id.add_transaction_button).isEnabled = !loading
    }

    private fun showAuthError(message: String) {
        authError.text = message
        authError.visibility = View.VISIBLE
    }

    private fun showDashboardError(message: String) {
        dashboardError.text = message
        dashboardError.visibility = View.VISIBLE
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun formatAmount(amount: Double): String = "%.2f €".format(amount)

    private data class DashboardData(
        val transactions: List<Transaction>,
        val categories: List<Category>,
        val summary: Summary
    )
}
