import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react'
import { sileo } from 'sileo'
import {
  createCategory,
  createGoal,
  createScheduledPayment,
  createTransaction,
  deleteGoal,
  deleteScheduledPayment,
  deleteTransaction,
  getCategories,
  getGoals,
  getScheduledPayments,
  getSummary,
  getTransactions,
  login,
  register,
  updateGoal,
} from './api'
import type { AuthUser, Category, CreateGoal, CreateScheduledPayment, CreateTransaction, Goal, PaymentFrequency, ScheduledPayment, Summary, Transaction, TransactionType, UpdateGoal } from './types'

const money = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' })
const dateFormatter = new Intl.DateTimeFormat('es-ES', { day: '2-digit', month: 'short' })

function errorMessage(requestError: unknown, fallback: string) {
  return requestError instanceof Error ? requestError.message : fallback
}

function rangeDates() {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  const end = new Date(now.getFullYear(), now.getMonth() + 1, 1)
  return { from: start.toISOString(), to: end.toISOString() }
}

function dateKey(date: Date) {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

function App() {
  const [user, setUser] = useState<AuthUser | null>(() => {
    const stored = localStorage.getItem('finance-user')
    if (!stored) return null
    try {
      return JSON.parse(stored) as AuthUser
    } catch {
      localStorage.removeItem('finance-user')
      return null
    }
  })
  const userId = user?.id ?? ''
  const [transactions, setTransactions] = useState<Transaction[]>([])
  const [categories, setCategories] = useState<Category[]>([])
  const [summary, setSummary] = useState<Summary | null>(null)
  const [scheduledPayments, setScheduledPayments] = useState<ScheduledPayment[]>([])
  const [goals, setGoals] = useState<Goal[]>([])
  const [period, setPeriod] = useState(rangeDates)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [transactionFormType, setTransactionFormType] = useState<TransactionType | null>(null)
  const [showCategoryForm, setShowCategoryForm] = useState(false)
  const [showPaymentForm, setShowPaymentForm] = useState(false)
  const [showGoalForm, setShowGoalForm] = useState(false)
  const [editingGoal, setEditingGoal] = useState<Goal | null>(null)
  const [showAllTransactions, setShowAllTransactions] = useState(false)
  const [activeSection, setActiveSection] = useState<'resumen' | 'movimientos' | 'categorias' | 'pagos' | 'objetivos'>('resumen')
  const [transactionFilter, setTransactionFilter] = useState<'ALL' | TransactionType>('ALL')
  const [transactionSearch, setTransactionSearch] = useState('')
  const [darkMode, setDarkMode] = useState(() => localStorage.getItem('finance-theme') === 'dark')

  useEffect(() => {
    document.documentElement.dataset.theme = darkMode ? 'dark' : 'light'
    localStorage.setItem('finance-theme', darkMode ? 'dark' : 'light')
  }, [darkMode])

  const loadData = useCallback(async () => {
    if (!userId) return
    setLoading(true)
    setError('')
    try {
      const [loadedTransactions, loadedCategories, loadedSummary, loadedPayments, loadedGoals] = await Promise.all([
        getTransactions(userId),
        getCategories(userId),
        getSummary(userId, period.from, period.to),
        getScheduledPayments(userId),
        getGoals(userId),
      ])
      setTransactions(loadedTransactions)
      setCategories(loadedCategories)
      setSummary(loadedSummary)
      setScheduledPayments(loadedPayments)
      setGoals(loadedGoals)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo conectar con el backend')
    } finally {
      setLoading(false)
    }
  }, [period, userId])

  useEffect(() => {
    if (user) void loadData()
  }, [loadData, user, userId])

  function saveUser(authenticatedUser: AuthUser) {
    localStorage.setItem('finance-user', JSON.stringify(authenticatedUser))
    setUser(authenticatedUser)
  }

  function logout() {
    localStorage.removeItem('finance-user')
    setUser(null)
    setTransactions([])
    setCategories([])
    setSummary(null)
    setScheduledPayments([])
    setGoals([])
  }

  function openTransactionForm(type?: TransactionType) {
    setTransactionFormType(type ?? null)
    setShowForm(true)
  }

  async function handleTransactionSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const payload: CreateTransaction = {
      type: form.get('type') as TransactionType,
      amount: Number(form.get('amount')),
      category: String(form.get('category')),
      description: String(form.get('description') ?? ''),
      occurredAt: new Date(`${String(form.get('date'))}T12:00:00`).toISOString(),
    }
    try {
      await createTransaction(userId, payload)
      setShowForm(false)
      await loadData()
      sileo.success({
        title: payload.type === 'INCOME' ? 'Ingreso registrado' : 'Gasto registrado',
        description: `${money.format(payload.amount)} · ${payload.category}`,
      })
    } catch (requestError) {
      sileo.error({ title: 'No se pudo guardar el movimiento', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
    }
  }

  async function handleCategorySubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const name = String(new FormData(event.currentTarget).get('name')).trim()
    if (!name) return
    try {
      await createCategory(userId, name)
      setShowCategoryForm(false)
      await loadData()
      sileo.success({ title: 'Categoría creada', description: `Se ha añadido “${name}”.` })
    } catch (requestError) {
      sileo.error({ title: 'No se pudo crear la categoría', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
    }
  }

  async function handleDelete(transaction: Transaction) {
    if (!window.confirm('¿Eliminar este movimiento?')) return
    try {
      await deleteTransaction(userId, transaction.id)
      await loadData()
      sileo.success({ title: 'Movimiento eliminado' })
    } catch (requestError) {
      sileo.error({ title: 'No se pudo eliminar el movimiento', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
    }
  }

  async function handlePaymentSubmit(event: FormEvent<HTMLFormElement>) {
      event.preventDefault()
      const form = new FormData(event.currentTarget)
      const payload: CreateScheduledPayment = {
        name: String(form.get('name')).trim(),
        amount: Number(form.get('amount')),
        category: String(form.get('category')).trim(),
        nextDueDate: String(form.get('nextDueDate')),
        frequency: form.get('frequency') as PaymentFrequency,
      }
      try {
        await createScheduledPayment(userId, payload)
        setShowPaymentForm(false)
        await loadData()
        sileo.success({ title: 'Pago programado', description: `“${payload.name}” se ha guardado correctamente.` })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo programar el pago', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleGoalSubmit(event: FormEvent<HTMLFormElement>) {
      event.preventDefault()
      const form = new FormData(event.currentTarget)
      const payload: CreateGoal = {
        name: String(form.get('name')).trim(),
        targetAmount: Number(form.get('targetAmount')),
        savedAmount: Number(form.get('savedAmount') || 0),
        deadline: String(form.get('deadline') || ''),
      }
      try {
        await createGoal(userId, payload)
        setShowGoalForm(false)
        await loadData()
        sileo.success({ title: 'Objetivo creado', description: `“${payload.name}” ya está en tu lista.` })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo crear el objetivo', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleGoalUpdate(event: FormEvent<HTMLFormElement>) {
      event.preventDefault()
      if (!editingGoal) return
      const form = new FormData(event.currentTarget)
      const payload: UpdateGoal = {
        name: String(form.get('name')).trim(),
        targetAmount: Number(form.get('targetAmount')),
        savedAmount: Number(form.get('savedAmount') || 0),
        deadline: String(form.get('deadline') || ''),
      }
      try {
        await updateGoal(userId, editingGoal.id, payload)
        setEditingGoal(null)
        await loadData()
        sileo.success({ title: 'Objetivo actualizado', description: `“${payload.name}” se ha guardado correctamente.` })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo editar el objetivo', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleDeletePayment(payment: ScheduledPayment) {
      if (!window.confirm('¿Eliminar este pago programado?')) return
      try {
        await deleteScheduledPayment(userId, payment.id)
        await loadData()
        sileo.success({ title: 'Pago eliminado' })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo eliminar el pago', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleDeleteGoal(goal: Goal) {
      if (!window.confirm('¿Eliminar este objetivo?')) return
      try {
        await deleteGoal(userId, goal.id)
        await loadData()
        sileo.success({ title: 'Objetivo eliminado' })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo eliminar el objetivo', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  const expenseCategories = useMemo(
    () => (summary?.byCategory ?? []).filter((item) => item.type === 'EXPENSE'),
    [summary],
  )
  const maxExpense = Math.max(...expenseCategories.map((item) => item.total), 1)
  const filteredTransactions = transactions.filter((transaction) => {
    const matchesType = transactionFilter === 'ALL' || transaction.type === transactionFilter
    const search = transactionSearch.trim().toLowerCase()
    const matchesSearch = !search
      || transaction.category.toLowerCase().includes(search)
      || transaction.description?.toLowerCase().includes(search)
    return matchesType && matchesSearch
  })

  if (!user) {
    return <AuthScreen onAuthenticated={saveUser} />
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand"><span className="brand-mark">+</span><span>números</span></div>
        <nav>
          <button className={`nav-item ${activeSection === 'resumen' ? 'active' : ''}`} onClick={() => setActiveSection('resumen')}><span>◈</span> Resumen</button>
          <button className={`nav-item ${activeSection === 'movimientos' ? 'active' : ''}`} onClick={() => setActiveSection('movimientos')}><span>↕</span> Movimientos</button>
          <button className={`nav-item ${activeSection === 'categorias' ? 'active' : ''}`} onClick={() => setActiveSection('categorias')}><span>⊞</span> Categorías</button>
          <button className={`nav-item ${activeSection === 'pagos' ? 'active' : ''}`} onClick={() => setActiveSection('pagos')}><span>◷</span> Pagos programados</button>
          <button className={`nav-item ${activeSection === 'objetivos' ? 'active' : ''}`} onClick={() => setActiveSection('objetivos')}><span>◎</span> Objetivos</button>
        </nav>
        <div className="sidebar-bottom">
          <div className="tip-card"><span className="tip-icon">✦</span><strong>Pequeños pasos</strong><p>Registrar tus gastos es el primer paso para tener el control.</p></div>
          <div className="profile"><span className="avatar">{user.name.slice(0, 1).toUpperCase()}</span><div><strong>{user.name}</strong><small>{user.email}</small></div><button className="logout-button" onClick={logout}>Salir</button></div>
        </div>
      </aside>

      <main className="content">
        <header className="topbar">
          <div><p className="eyebrow">TU ESPACIO FINANCIERO</p><h1>{activeSection === 'movimientos' ? 'Movimientos' : activeSection === 'categorias' ? 'Categorías' : activeSection === 'pagos' ? 'Pagos programados' : activeSection === 'objetivos' ? 'Objetivos' : 'Resumen'}</h1></div>
          <div className="header-actions">
            <div className="user-field"><span>Sesión iniciada</span><strong>{user.name}</strong></div>
            <button className="theme-toggle" onClick={() => setDarkMode((current) => !current)} aria-label={darkMode ? 'Cambiar a modo claro' : 'Cambiar a modo oscuro'}>{darkMode ? '☀ Claro' : '☾ Oscuro'}</button>
            <button className="primary-button" onClick={() => openTransactionForm()}>+ Añadir movimiento</button>
          </div>
        </header>

        {error && <div className="alert"><strong>No se ha podido cargar:</strong> {error}<button onClick={() => void loadData()}>Reintentar</button></div>}

        {activeSection === 'resumen' && <section className="period-row" id="resumen">
          <div><h2>Este mes</h2><p>Tu actividad financiera de un vistazo</p></div>
          <div className="period-controls"><button className="period-button" onClick={() => setPeriod(rangeDates())}>↻ Actualizar</button><span className="period-label">{new Intl.DateTimeFormat('es-ES', { month: 'long', year: 'numeric' }).format(new Date())}</span></div>
        </section>}

        {activeSection === 'resumen' && <section className="stats-grid">
          <StatCard label="Ingresos" value={summary?.totalIncome ?? 0} tone="income" icon="↗" loading={loading} />
          <StatCard label="Gastos" value={summary?.totalExpenses ?? 0} tone="expense" icon="↘" loading={loading} />
          <StatCard label="Balance disponible" value={summary?.balance ?? 0} tone="balance" icon="◒" loading={loading} />
        </section>}

        {activeSection === 'resumen' && <section className="dashboard-grid">
          <div className="panel spending-panel">
            <div className="panel-heading"><div><h2>En qué se va tu dinero</h2><p>Gastos agrupados por categoría</p></div><span className="panel-icon">⌁</span></div>
            {expenseCategories.length === 0 && !loading ? <EmptyState text="Aún no hay gastos en este periodo." /> : <div className="bars">{expenseCategories.slice(0, 6).map((item) => <div className="bar-row" key={item.category}><div className="bar-label"><span>{item.category}</span><strong>{money.format(item.total)}</strong></div><div className="bar-track"><div className="bar-fill" style={{ width: `${(item.total / maxExpense) * 100}%` }} /></div></div>)}</div>}
          </div>
          <div className="panel quick-panel">
            <div className="panel-heading"><div><h2>Acciones rápidas</h2><p>Gestiona tu información</p></div><span className="panel-icon">✦</span></div>
            <button className="quick-action" onClick={() => openTransactionForm('EXPENSE')}><span className="action-icon purple">＋</span><span><strong>Registrar gasto</strong><small>Añade una nueva salida</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => openTransactionForm('INCOME')}><span className="action-icon green">↗</span><span><strong>Registrar ingreso</strong><small>Actualiza tus entradas</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => setShowCategoryForm(true)}><span className="action-icon yellow">⊞</span><span><strong>Nueva categoría</strong><small>Personaliza tus gastos</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => setShowPaymentForm(true)}><span className="action-icon purple">◷</span><span><strong>Programar pago</strong><small>No olvides tus recibos</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => setShowGoalForm(true)}><span className="action-icon green">◎</span><span><strong>Crear objetivo</strong><small>Planifica tus metas</small></span><b>›</b></button>
          </div>
        </section>}

        {activeSection === 'resumen' && <section className="panel transactions-panel" id="movimientos">
          <div className="panel-heading"><div><h2>Movimientos</h2><p>Consulta y gestiona todas tus operaciones</p></div><button className="text-button" onClick={() => openTransactionForm()}>Añadir <span>＋</span></button></div>
          {transactions.length === 0 && !loading ? <EmptyState text="Todavía no tienes movimientos registrados." /> : <div className="transaction-list">{transactions.slice(0, showAllTransactions ? undefined : 6).map((transaction) => <div className="transaction-row" key={transaction.id}><span className={`transaction-icon ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '↗' : '↘'}</span><div className="transaction-name"><strong>{transaction.description || transaction.category}</strong><small>{transaction.category} · {dateFormatter.format(new Date(transaction.occurredAt))}</small></div><strong className={`amount ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '+' : '-'}{money.format(transaction.amount)}</strong><button className="delete-button" title="Eliminar" onClick={() => void handleDelete(transaction)}>×</button></div>)}</div>}
          {transactions.length > 6 && <button className="text-button list-toggle" onClick={() => setShowAllTransactions((current) => !current)}>{showAllTransactions ? 'Mostrar menos' : `Ver todos (${transactions.length})`} <span>{showAllTransactions ? '↑' : '→'}</span></button>}
        </section>}

        {activeSection === 'resumen' && <section className="panel categories-panel" id="categorias">
          <div className="panel-heading"><div><h2>Categorías</h2><p>Distribución de tus gastos por categoría</p></div><button className="text-button" onClick={() => setShowCategoryForm(true)}>Añadir <span>＋</span></button></div>
          {expenseCategories.length === 0 && !loading ? <EmptyState text="Aún no hay gastos categorizados en este periodo." /> : <CategoryChart items={expenseCategories} />}
          <div className="category-chips">{categories.map((category) => <span className={category.defaultCategory ? 'category-chip' : 'category-chip custom'} key={category.id}>{category.name}</span>)}</div>
        </section>}

        {activeSection === 'movimientos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Todos tus movimientos</h2><p>Revisa, busca y gestiona tus ingresos y gastos.</p></div><button className="primary-button" onClick={() => openTransactionForm()}>+ Añadir movimiento</button></div>
          <div className="transaction-toolbar">
            <input aria-label="Buscar movimientos" placeholder="Buscar por descripción o categoría" value={transactionSearch} onChange={(event) => setTransactionSearch(event.target.value)} />
            <div className="filter-buttons">
              <button className={transactionFilter === 'ALL' ? 'selected' : ''} onClick={() => setTransactionFilter('ALL')}>Todos</button>
              <button className={transactionFilter === 'INCOME' ? 'selected income-filter' : ''} onClick={() => setTransactionFilter('INCOME')}>Ingresos</button>
              <button className={transactionFilter === 'EXPENSE' ? 'selected expense-filter' : ''} onClick={() => setTransactionFilter('EXPENSE')}>Gastos</button>
            </div>
          </div>
          {filteredTransactions.length === 0 && !loading ? <EmptyState text={transactions.length === 0 ? 'Todavía no tienes movimientos registrados.' : 'No hay movimientos que coincidan con el filtro.'} /> : <div className="transaction-list">{filteredTransactions.map((transaction) => <div className="transaction-row" key={transaction.id}><span className={`transaction-icon ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '↗' : '↘'}</span><div className="transaction-name"><strong>{transaction.description || transaction.category}</strong><small>{transaction.category} · {dateFormatter.format(new Date(transaction.occurredAt))}</small></div><strong className={`amount ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '+' : '-'}{money.format(transaction.amount)}</strong><button className="delete-button" title="Eliminar" onClick={() => void handleDelete(transaction)}>×</button></div>)}</div>}
        </section>}

        {activeSection === 'categorias' && <section className="panel categories-page">
          <div className="section-intro"><div><h2>Tus categorías</h2><p>Consulta cómo se distribuyen tus gastos.</p></div><button className="primary-button" onClick={() => setShowCategoryForm(true)}>+ Nueva categoría</button></div>
          {expenseCategories.length === 0 && !loading ? <EmptyState text="Aún no hay gastos categorizados en este periodo." /> : <CategoryChart items={expenseCategories} />}
          <div className="category-chips">{categories.map((category) => <span className={category.defaultCategory ? 'category-chip' : 'category-chip custom'} key={category.id}>{category.name}</span>)}</div>
        </section>}

        {activeSection === 'pagos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Pagos programados</h2><p>Ten control de tus próximos recibos y pagos recurrentes.</p></div><button className="primary-button" onClick={() => setShowPaymentForm(true)}>+ Programar pago</button></div>
          {scheduledPayments.length === 0 ? <EmptyState text="Aún no tienes pagos programados." /> : <div className="transaction-list">{scheduledPayments.map((payment) => <div className="transaction-row" key={payment.id}><span className="transaction-icon expense">◷</span><div className="transaction-name"><strong>{payment.name}</strong><small>{payment.category} · {new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium' }).format(new Date(`${payment.nextDueDate}T12:00:00`))} · {payment.frequency === 'ONCE' ? 'Una vez' : payment.frequency === 'WEEKLY' ? 'Semanal' : 'Mensual'}</small></div><strong className="amount expense">{money.format(payment.amount)}</strong><button className="delete-button" title="Eliminar" onClick={() => void handleDeletePayment(payment)}>×</button></div>)}</div>}
        </section>}

        {activeSection === 'objetivos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Tus objetivos</h2><p>Ahorra con una meta clara y mide tu progreso.</p></div><button className="primary-button" onClick={() => setShowGoalForm(true)}>+ Crear objetivo</button></div>
          <GoalCalendar goals={goals} onEditGoal={setEditingGoal} />
          {goals.length === 0 ? <EmptyState text="Aún no tienes objetivos creados." /> : <div className="goal-list">{goals.map((goal) => <div className="goal-card" key={goal.id}><div className="panel-heading"><div><h2>{goal.name}</h2><p>{goal.deadline ? `Fecha límite: ${new Intl.DateTimeFormat('es-ES').format(new Date(`${goal.deadline}T12:00:00`))}` : 'Sin fecha límite'}</p></div><div className="goal-actions"><button className="edit-button" onClick={() => setEditingGoal(goal)}>Editar</button><button className="delete-button" title="Eliminar" onClick={() => void handleDeleteGoal(goal)}>×</button></div></div><div className="goal-progress"><div style={{ width: `${Math.min(goal.savedAmount / goal.targetAmount * 100, 100)}%` }} /></div><div className="goal-values"><strong>{money.format(goal.savedAmount)}</strong><span>de {money.format(goal.targetAmount)}</span></div></div>)}</div>}
        </section>}

        <footer>Modo de pruebas · Conectado a <code>localhost:8080</code></footer>
      </main>

      {showForm && <TransactionModal categories={categories} initialType={transactionFormType ?? undefined} fixedType={transactionFormType !== null} onClose={() => setShowForm(false)} onSubmit={handleTransactionSubmit} />}
      {showCategoryForm && <Modal title="Nueva categoría" onClose={() => setShowCategoryForm(false)}><form className="modal-form" onSubmit={(event) => void handleCategorySubmit(event)}><label>Nombre de la categoría<input name="name" maxLength={80} required autoFocus placeholder="Ej. Viajes" /></label><button className="primary-button full" type="submit">Crear categoría</button></form></Modal>}
      {showPaymentForm && <PaymentModal categories={categories} onClose={() => setShowPaymentForm(false)} onSubmit={handlePaymentSubmit} />}
      {showGoalForm && <GoalModal onClose={() => setShowGoalForm(false)} onSubmit={handleGoalSubmit} />}
      {editingGoal && <GoalModal goal={editingGoal} onClose={() => setEditingGoal(null)} onSubmit={handleGoalUpdate} />}
    </div>
  )
}

function AuthScreen({ onAuthenticated }: { onAuthenticated: (user: AuthUser) => void }) {
  const [registerMode, setRegisterMode] = useState(false)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    setLoading(true)
    setError('')
    try {
      const authenticatedUser = registerMode
        ? await register(String(form.get('name')), String(form.get('email')), String(form.get('password')))
        : await login(String(form.get('email')), String(form.get('password')))
      onAuthenticated(authenticatedUser)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo iniciar sesión')
    } finally {
      setLoading(false)
    }
  }

  return <main className="auth-page"><div className="auth-card"><div className="brand auth-brand"><span className="brand-mark">+</span><span>números</span></div><h1>{registerMode ? 'Crea tu cuenta' : 'Bienvenido de nuevo'}</h1><p className="auth-subtitle">{registerMode ? 'Tu ID se generará automáticamente al registrarte.' : 'Inicia sesión para ver tus movimientos.'}</p>{error && <div className="alert">{error}</div>}<form className="modal-form" onSubmit={(event) => void handleSubmit(event)}>{registerMode && <label>Nombre<input name="name" maxLength={80} required autoFocus /></label>}<label>Correo electrónico<input name="email" type="email" required autoFocus={!registerMode} /></label><label>Contraseña<input name="password" type="password" minLength={8} required /></label><button className="primary-button full" disabled={loading} type="submit">{loading ? 'Cargando...' : registerMode ? 'Registrarme' : 'Iniciar sesión'}</button></form><button className="auth-switch" onClick={() => { setRegisterMode(!registerMode); setError('') }}>{registerMode ? 'Ya tengo una cuenta' : 'Crear una cuenta nueva'}</button></div></main>
}

function StatCard({ label, value, tone, icon, loading }: { label: string; value: number; tone: string; icon: string; loading: boolean }) {
  return <div className={`stat-card ${tone}`}><div className="stat-top"><span>{label}</span><span className="stat-icon">{icon}</span></div><strong>{loading ? '—' : money.format(value)}</strong><small>{tone === 'balance' ? 'Ingresos menos gastos' : 'Este mes'}</small></div>
}

function CategoryChart({ items }: { items: Summary['byCategory'] }) {
  const total = items.reduce((sum, item) => sum + item.total, 0)
  const colors = ['#bcff69', '#cbb0ff', '#80b7ff', '#ffd476', '#ff9aab', '#8dd8c5']
  let offset = 0
  const gradient = items.map((item, index) => {
    const start = offset
    offset += (item.total / total) * 100
    return `${colors[index % colors.length]} ${start}% ${offset}%`
  }).join(', ')

  return <div className="category-chart">
    <div className="donut" style={{ background: `conic-gradient(${gradient})` }}>
      <div className="donut-hole"><strong>{money.format(total)}</strong><span>gastos</span></div>
    </div>
    <div className="chart-legend">{items.map((item, index) => <div className="legend-item" key={item.category}><span className="legend-dot" style={{ background: colors[index % colors.length] }} /><span>{item.category}</span><strong>{money.format(item.total)}</strong></div>)}</div>
  </div>
}

function TransactionModal({ categories, initialType, fixedType, onClose, onSubmit }: { categories: Category[]; initialType?: TransactionType; fixedType?: boolean; onClose: () => void; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<void> }) {
  const [type, setType] = useState<TransactionType>(initialType ?? 'EXPENSE')
  const incomeCategories = ['Salario', 'Freelance', 'Inversiones', 'Otros ingresos']
  const options = type === 'INCOME' ? incomeCategories : categories.map((category) => category.name)

  return <Modal title={fixedType ? (type === 'INCOME' ? 'Registrar ingreso' : 'Registrar gasto') : (type === 'INCOME' ? 'Añadir ingreso' : 'Añadir gasto')} onClose={onClose}>
    <form className={`modal-form transaction-form ${type.toLowerCase()}`} onSubmit={(event) => void onSubmit(event)}>
      {fixedType ? <input type="hidden" name="type" value={type} /> : <label>Tipo<select name="type" value={type} onChange={(event) => setType(event.target.value as TransactionType)}><option value="EXPENSE">Gasto</option><option value="INCOME">Ingreso</option></select></label>}
      <div className="form-grid"><label>Importe (€)<input name="amount" type="number" min="0.01" step="0.01" required placeholder="0,00" /></label><label>Fecha<input name="date" type="date" required defaultValue={new Date().toISOString().slice(0, 10)} /></label></div>
      <label>{type === 'INCOME' ? 'Origen del ingreso' : 'Categoría'}<select name="category" required>{options.map((option) => <option key={option} value={option}>{option}</option>)}</select></label>
      <label>Descripción<input name="description" maxLength={255} placeholder={type === 'INCOME' ? 'Ej. Nómina mensual' : 'Ej. Compra semanal'} /></label>
      <button className="primary-button full" type="submit">{type === 'INCOME' ? 'Guardar ingreso' : 'Guardar gasto'}</button>
    </form>
  </Modal>
}

function PaymentModal({ categories, onClose, onSubmit }: { categories: Category[]; onClose: () => void; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<void> }) {
  return <Modal title="Programar pago" onClose={onClose}><form className="modal-form" onSubmit={(event) => void onSubmit(event)}>
    <label>Nombre del pago<input name="name" maxLength={120} required autoFocus placeholder="Ej. Alquiler" /></label>
    <div className="form-grid"><label>Importe (€)<input name="amount" type="number" min="0.01" step="0.01" required /></label><label>Próxima fecha<input name="nextDueDate" type="date" required defaultValue={new Date().toISOString().slice(0, 10)} /></label></div>
    <label>Categoría<select name="category" required>{categories.map((category) => <option key={category.id} value={category.name}>{category.name}</option>)}</select></label>
    <label>Frecuencia<select name="frequency" defaultValue="MONTHLY"><option value="ONCE">Una vez</option><option value="WEEKLY">Semanal</option><option value="MONTHLY">Mensual</option></select></label>
    <button className="primary-button full" type="submit">Programar pago</button>
  </form></Modal>
}

function GoalCalendar({ goals, onEditGoal }: { goals: Goal[]; onEditGoal: (goal: Goal) => void }) {
  const [month, setMonth] = useState(() => {
    const now = new Date()
    return new Date(now.getFullYear(), now.getMonth(), 1)
  })
  const [selectedDate, setSelectedDate] = useState(() => new Date())
  const firstDayOffset = (month.getDay() + 6) % 7
  const daysInMonth = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate()
  const cellCount = Math.ceil((firstDayOffset + daysInMonth) / 7) * 7
  const days = Array.from({ length: cellCount }, (_, index) => new Date(month.getFullYear(), month.getMonth(), index - firstDayOffset + 1))
  const monthLabel = new Intl.DateTimeFormat('es-ES', { month: 'long', year: 'numeric' }).format(month)
  const selectedKey = dateKey(selectedDate)
  const selectedGoals = goals.filter((goal) => goal.deadline === selectedKey)
  const todayKey = dateKey(new Date())
  const weekdays = ['Lun', 'Mar', 'Mié', 'Jue', 'Vie', 'Sáb', 'Dom']

  function showMonth(date: Date) {
    const nextMonth = new Date(date.getFullYear(), date.getMonth(), 1)
    setMonth(nextMonth)
    setSelectedDate(nextMonth)
  }

  return <div className="goal-calendar">
    <div className="calendar-toolbar">
      <div><h3>Calendario de objetivos</h3><p>Fechas límite de tus metas</p></div>
      <div className="calendar-month-controls">
        <button className="calendar-nav" aria-label="Mes anterior" onClick={() => showMonth(new Date(month.getFullYear(), month.getMonth() - 1, 1))}>‹</button>
        <strong>{monthLabel}</strong>
        <button className="calendar-nav" aria-label="Mes siguiente" onClick={() => showMonth(new Date(month.getFullYear(), month.getMonth() + 1, 1))}>›</button>
        <button className="calendar-today" onClick={() => showMonth(new Date())}>Hoy</button>
      </div>
    </div>
    <div className="goal-calendar-grid">
      <div className="calendar-month">
        <div className="calendar-days">
          {weekdays.map((weekday) => <span className="calendar-weekday" key={weekday}>{weekday}</span>)}
          {days.map((day) => {
            const key = dateKey(day)
            const dayGoals = goals.filter((goal) => goal.deadline === key)
            const isCurrentMonth = day.getMonth() === month.getMonth()
            return <button
              aria-label={`${new Intl.DateTimeFormat('es-ES', { dateStyle: 'full' }).format(day)}${dayGoals.length ? `, ${dayGoals.length} ${dayGoals.length === 1 ? 'objetivo' : 'objetivos'}` : ''}`}
              aria-pressed={key === selectedKey}
              className={`calendar-day${isCurrentMonth ? '' : ' outside-month'}${key === selectedKey ? ' selected' : ''}${key === todayKey ? ' today' : ''}`}
              key={key}
              onClick={() => {
                setSelectedDate(day)
                if (!isCurrentMonth) setMonth(new Date(day.getFullYear(), day.getMonth(), 1))
              }}
            >
              <span className="calendar-day-number">{day.getDate()}</span>
              <span className="calendar-goal-markers">{dayGoals.slice(0, 2).map((goal) => <span className="calendar-goal-marker" key={goal.id}>{goal.name}</span>)}{dayGoals.length > 2 && <span className="calendar-more">+{dayGoals.length - 2} más</span>}</span>
            </button>
          })}
        </div>
      </div>
      <aside className="calendar-agenda">
        <p className="eyebrow">OBJETIVOS DEL DÍA</p>
        <h4>{new Intl.DateTimeFormat('es-ES', { day: 'numeric', month: 'long', year: 'numeric' }).format(selectedDate)}</h4>
        {selectedGoals.length === 0
          ? <p className="calendar-empty">No hay objetivos con fecha límite este día.</p>
          : <div className="calendar-agenda-list">{selectedGoals.map((goal) => <button className="calendar-agenda-goal" key={goal.id} onClick={() => onEditGoal(goal)}><strong>{goal.name}</strong><span>{money.format(goal.savedAmount)} de {money.format(goal.targetAmount)}</span><small>Editar objetivo ›</small></button>)}</div>}
      </aside>
    </div>
  </div>
}

function GoalModal({ goal, onClose, onSubmit }: { goal?: Goal; onClose: () => void; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<void> }) {
  return <Modal title={goal ? 'Editar objetivo' : 'Crear objetivo'} onClose={onClose}><form className="modal-form" onSubmit={(event) => void onSubmit(event)}>
    <label>Nombre del objetivo<input name="name" maxLength={120} required autoFocus placeholder="Ej. Viaje de verano" defaultValue={goal?.name ?? ''} /></label>
    <div className="form-grid"><label>Importe objetivo (€)<input name="targetAmount" type="number" min="0.01" step="0.01" required defaultValue={goal?.targetAmount} /></label><label>{goal ? 'Cantidad disponible / ahorrada (€)' : 'Ahorrado (€)'}<input name="savedAmount" type="number" min="0" step="0.01" defaultValue={goal?.savedAmount ?? 0} /></label></div>
    <label>Fecha límite (opcional)<input name="deadline" type="date" defaultValue={goal?.deadline ?? ''} /></label>
    <button className="primary-button full" type="submit">{goal ? 'Guardar cambios' : 'Crear objetivo'}</button>
  </form></Modal>
}

function EmptyState({ text }: { text: string }) {
  return <div className="empty-state"><span>○</span><p>{text}</p></div>
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return <div className="modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}><div className="modal"><div className="modal-heading"><h2>{title}</h2><button onClick={onClose} aria-label="Cerrar">×</button></div>{children}</div></div>
}

export default App
