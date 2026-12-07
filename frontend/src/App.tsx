import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react'
import { sileo } from 'sileo'
import BankingSection from './BankingSection'
import {
  createCategory,
  addGoalContribution,
  createGoal,
  createScheduledPayment,
  createTransaction,
  deleteGoal,
  deleteScheduledPayment,
  deleteTransaction,
  forgotPassword,
  getCategories,
  getCurrentUser,
  getGoals,
  getGoalContributions,
  getNotificationSettings,
  getScheduledPayments,
  getSummary,
  getTransactions,
  login,
  logout as logoutRequest,
  register,
  resetPassword,
  unsubscribe,
  updateGoal,
  updateNotificationSettings,
  ApiError,
} from './api'
import type { AddGoalContributionResult, AuthUser, Category, CreateGoal, CreateScheduledPayment, CreateTransaction, Goal, GoalContribution, NotificationSettings, PaymentFrequency, ScheduledPayment, Summary, Transaction, TransactionSource, TransactionType, UnsubscribeType, UpdateGoal } from './types'

const money = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' })
const dateFormatter = new Intl.DateTimeFormat('es-ES', { day: '2-digit', month: 'short' })
const sourceLabels: Record<TransactionSource, string> = { CASH: 'Efectivo', BANK: 'Banco' }

function errorMessage(requestError: unknown, fallback: string) {
  return requestError instanceof Error ? requestError.message : fallback
}

function rangeDates() {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  const end = new Date(now.getFullYear(), now.getMonth() + 1, 1)
  return { from: start.toISOString(), to: end.toISOString() }
}

/** Lee y quita de la URL el token de "#reset=..." del correo de recuperación. */
function takeResetToken(): string | null {
  const match = window.location.hash.match(/^#reset=([A-Za-z0-9_-]+)$/)
  if (!match) return null
  window.history.replaceState({}, '', `${window.location.pathname}${window.location.search}`)
  return match[1]
}

const longDate = new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium' })
const frequencyLabels: Record<PaymentFrequency, string> = { ONCE: 'Una vez', WEEKLY: 'Semanal', MONTHLY: 'Mensual' }

/** Días desde hoy hasta una fecha "YYYY-MM-DD" (negativo si ya pasó). */
function daysUntil(isoDate: string) {
  const today = new Date()
  const start = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())
  const [year, month, day] = isoDate.split('-').map(Number)
  return Math.round((Date.UTC(year, month - 1, day) - start) / 86_400_000)
}

function dueLabel(payment: ScheduledPayment) {
  if (payment.overdue) return { text: 'Vencido', tone: 'overdue' }
  const days = daysUntil(payment.nextOccurrence)
  if (days <= 0) return { text: 'Hoy', tone: 'today' }
  if (days === 1) return { text: 'Mañana', tone: 'soon' }
  return { text: `En ${days} días`, tone: days <= 7 ? 'soon' : 'later' }
}

/** Lee y quita de la URL "#unsubscribe=<token>&type=SUMMARY|ALERTS|ALL" de los correos. */
function takeUnsubscribeLink(): { token: string; type: UnsubscribeType } | null {
  const match = window.location.hash.match(/^#unsubscribe=([A-Za-z0-9_-]+)(?:&type=(SUMMARY|ALERTS|ALL))?$/)
  if (!match) return null
  window.history.replaceState({}, '', `${window.location.pathname}${window.location.search}`)
  return { token: match[1], type: (match[2] as UnsubscribeType | undefined) ?? 'ALL' }
}

function dateKey(date: Date) {
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day}`
}

function App() {
  const [user, setUser] = useState<AuthUser | null>(null)
  const [authLoading, setAuthLoading] = useState(true)
  const [authLoadError, setAuthLoadError] = useState('')
  const [resetToken, setResetToken] = useState<string | null>(takeResetToken)
  const [unsubscribeLink, setUnsubscribeLink] = useState(takeUnsubscribeLink)
  const [authNotice, setAuthNotice] = useState('')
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
  const [goalActivity, setGoalActivity] = useState<{ goal: Goal; tab: 'contribute' | 'history' } | null>(null)
  const [showAllTransactions, setShowAllTransactions] = useState(false)
  const [activeSection, setActiveSection] = useState<'resumen' | 'movimientos' | 'categorias' | 'pagos' | 'objetivos' | 'bancos' | 'ajustes'>(
    () => new URLSearchParams(window.location.search).has('banking') ? 'bancos' : 'resumen',
  )
  const [transactionFilter, setTransactionFilter] = useState<'ALL' | TransactionType>('ALL')
  const [transactionSourceFilter, setTransactionSourceFilter] = useState<'ALL' | TransactionSource>('ALL')
  const [summarySource, setSummarySource] = useState<'ALL' | TransactionSource>('ALL')
  const [transactionSearch, setTransactionSearch] = useState('')
  const [darkMode, setDarkMode] = useState(() => localStorage.getItem('finance-theme') === 'dark')

  useEffect(() => {
    document.documentElement.dataset.theme = darkMode ? 'dark' : 'light'
    localStorage.setItem('finance-theme', darkMode ? 'dark' : 'light')
  }, [darkMode])

  useEffect(() => {
    let active = true
    getCurrentUser().then((authenticatedUser) => {
      if (active) setUser(authenticatedUser)
    }).catch((requestError: unknown) => {
      if (active && (!(requestError instanceof ApiError) || requestError.status !== 401)) {
        setAuthLoadError(errorMessage(requestError, 'No se pudo verificar la sesión.'))
      }
    }).finally(() => {
      if (active) setAuthLoading(false)
    })
    return () => { active = false }
  }, [])

  const loadData = useCallback(async () => {
    if (!user) return
    setLoading(true)
    setError('')
    try {
      const [loadedTransactions, loadedCategories, loadedSummary, loadedPayments, loadedGoals] = await Promise.all([
        getTransactions(),
        getCategories(),
        getSummary(period.from, period.to, summarySource === 'ALL' ? undefined : summarySource),
        getScheduledPayments(),
        getGoals(),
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
  }, [period, summarySource, user])

  useEffect(() => {
    if (user) void loadData()
  }, [loadData, user])

  function saveUser(authenticatedUser: AuthUser) {
    setAuthLoadError('')
    setUser(authenticatedUser)
  }

  async function logout() {
    try {
      await logoutRequest()
      setUser(null)
      setTransactions([])
      setCategories([])
      setSummary(null)
      setScheduledPayments([])
      setGoals([])
    } catch (requestError) {
      sileo.error({ title: 'No se pudo cerrar la sesión', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
    }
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
      await createTransaction(payload)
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
      await createCategory(name)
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
      await deleteTransaction(transaction.id)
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
        await createScheduledPayment(payload)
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
        await createGoal(payload)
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
        await updateGoal(editingGoal.id, payload)
        setEditingGoal(null)
        await loadData()
        sileo.success({ title: 'Objetivo actualizado', description: `“${payload.name}” se ha guardado correctamente.` })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo editar el objetivo', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleGoalContribution(goalId: string, amount: number, note: string): Promise<AddGoalContributionResult> {
      const result = await addGoalContribution(goalId, amount, note)
      setGoals((current) => current.map((goal) => goal.id === result.goal.id ? result.goal : goal))
      sileo.success({ title: 'Aportación añadida', description: `Has añadido ${money.format(amount)} a “${result.goal.name}”.` })
      return result
  }

  async function handleDeletePayment(payment: ScheduledPayment) {
      if (!window.confirm('¿Eliminar este pago programado?')) return
      try {
        await deleteScheduledPayment(payment.id)
        await loadData()
        sileo.success({ title: 'Pago eliminado' })
      } catch (requestError) {
        sileo.error({ title: 'No se pudo eliminar el pago', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
      }
  }

  async function handleDeleteGoal(goal: Goal) {
      if (!window.confirm('¿Eliminar este objetivo?')) return
      try {
        await deleteGoal(goal.id)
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
    const matchesSource = transactionSourceFilter === 'ALL' || transaction.source === transactionSourceFilter
    const search = transactionSearch.trim().toLowerCase()
    const matchesSearch = !search
      || transaction.category.toLowerCase().includes(search)
      || transaction.description?.toLowerCase().includes(search)
    return matchesType && matchesSource && matchesSearch
  })

  if (unsubscribeLink) {
    return <UnsubscribeScreen link={unsubscribeLink} onDone={() => setUnsubscribeLink(null)} />
  }

  if (resetToken) {
    return <ResetPasswordScreen token={resetToken} onDone={(notice) => { setResetToken(null); setAuthNotice(notice) }} />
  }

  if (authLoading) {
    return <main className="auth-page"><div className="auth-card">Comprobando sesión...</div></main>
  }

  if (!user) {
    return <AuthScreen initialError={authLoadError} initialNotice={authNotice} onAuthenticated={saveUser} />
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
          <button className={`nav-item ${activeSection === 'bancos' ? 'active' : ''}`} onClick={() => setActiveSection('bancos')}><span>€</span> Cuentas bancarias</button>
          <button className={`nav-item ${activeSection === 'ajustes' ? 'active' : ''}`} onClick={() => setActiveSection('ajustes')}><span>⚙</span> Ajustes</button>
        </nav>
        <div className="sidebar-bottom">
          <div className="tip-card"><span className="tip-icon">✦</span><strong>Pequeños pasos</strong><p>Registrar tus gastos es el primer paso para tener el control.</p></div>
          <div className="profile"><span className="avatar">{user.name.slice(0, 1).toUpperCase()}</span><div><strong>{user.name}</strong><small>{user.email}</small></div><button className="logout-button" onClick={logout}>Salir</button></div>
        </div>
      </aside>

      <main className="content">
        <header className="topbar">
          <div><p className="eyebrow">TU ESPACIO FINANCIERO</p><h1>{activeSection === 'movimientos' ? 'Movimientos' : activeSection === 'categorias' ? 'Categorías' : activeSection === 'pagos' ? 'Pagos programados' : activeSection === 'objetivos' ? 'Objetivos' : activeSection === 'bancos' ? 'Cuentas bancarias' : activeSection === 'ajustes' ? 'Ajustes' : 'Resumen'}</h1></div>
          <div className="header-actions">
            <div className="user-field"><span>Sesión iniciada</span><strong>{user.name}</strong></div>
            <button className="theme-toggle" onClick={() => setDarkMode((current) => !current)} aria-label={darkMode ? 'Cambiar a modo claro' : 'Cambiar a modo oscuro'}>{darkMode ? '☀ Claro' : '☾ Oscuro'}</button>
            <button className="primary-button" onClick={() => openTransactionForm()}>+ Añadir movimiento</button>
          </div>
        </header>

        {error && <div className="alert"><strong>No se ha podido cargar:</strong> {error}<button onClick={() => void loadData()}>Reintentar</button></div>}

        {activeSection === 'resumen' && <section className="period-row" id="resumen">
          <div><h2>Este mes</h2><p>Tu actividad financiera de un vistazo</p></div>
          <div className="period-controls"><SourceFilter value={summarySource} onChange={setSummarySource} /><button className="period-button" onClick={() => setPeriod(rangeDates())}>↻ Actualizar</button><span className="period-label">{new Intl.DateTimeFormat('es-ES', { month: 'long', year: 'numeric' }).format(new Date())}</span></div>
        </section>}

        {activeSection === 'resumen' && <section className="stats-grid">
          <StatCard label="Ingresos" value={summary?.totalIncome ?? 0} tone="income" icon="↗" loading={loading} />
          <StatCard label="Gastos" value={summary?.totalExpenses ?? 0} tone="expense" icon="↘" loading={loading} />
          <StatCard label="Balance disponible" value={summary?.balance ?? 0} tone="balance" icon="◒" loading={loading} />
        </section>}

        {activeSection === 'resumen' && summary && <MoneyPanel summary={summary} onConnectBank={() => setActiveSection('bancos')} />}

        {activeSection === 'resumen' && <UpcomingPaymentsPanel payments={scheduledPayments} onOpen={() => setActiveSection('pagos')} onCreate={() => setShowPaymentForm(true)} />}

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
            <button className="quick-action" onClick={() => setActiveSection('bancos')}><span className="action-icon yellow">€</span><span><strong>Añadir cuenta bancaria</strong><small>Vincula tu banco en solo lectura</small></span><b>›</b></button>
          </div>
        </section>}

        {activeSection === 'resumen' && <section className="panel transactions-panel" id="movimientos">
          <div className="panel-heading"><div><h2>Movimientos</h2><p>Consulta y gestiona todas tus operaciones</p></div><button className="text-button" onClick={() => openTransactionForm()}>Añadir <span>＋</span></button></div>
          {transactions.length === 0 && !loading ? <EmptyState text="Todavía no tienes movimientos registrados." /> : <div className="transaction-list">{transactions.slice(0, showAllTransactions ? undefined : 6).map((transaction) => <TransactionRow key={transaction.id} transaction={transaction} onDelete={handleDelete} />)}</div>}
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
            <SourceFilter value={transactionSourceFilter} onChange={setTransactionSourceFilter} />
          </div>
          {filteredTransactions.length === 0 && !loading ? <EmptyState text={transactions.length === 0 ? 'Todavía no tienes movimientos registrados.' : 'No hay movimientos que coincidan con el filtro.'} /> : <div className="transaction-list">{filteredTransactions.map((transaction) => <TransactionRow key={transaction.id} transaction={transaction} onDelete={handleDelete} />)}</div>}
        </section>}

        {activeSection === 'categorias' && <section className="panel categories-page">
          <div className="section-intro"><div><h2>Tus categorías</h2><p>Consulta cómo se distribuyen tus gastos.</p></div><button className="primary-button" onClick={() => setShowCategoryForm(true)}>+ Nueva categoría</button></div>
          {expenseCategories.length === 0 && !loading ? <EmptyState text="Aún no hay gastos categorizados en este periodo." /> : <CategoryChart items={expenseCategories} />}
          <div className="category-chips">{categories.map((category) => <span className={category.defaultCategory ? 'category-chip' : 'category-chip custom'} key={category.id}>{category.name}</span>)}</div>
        </section>}

        {activeSection === 'pagos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Pagos programados</h2><p>Ten control de tus próximos recibos y pagos recurrentes.</p></div><button className="primary-button" onClick={() => setShowPaymentForm(true)}>+ Programar pago</button></div>
          {scheduledPayments.length === 0 ? <EmptyState text="Aún no tienes pagos programados." /> : <div className="transaction-list">{scheduledPayments.map((payment) => <PaymentRow key={payment.id} payment={payment} onDelete={handleDeletePayment} />)}</div>}
        </section>}

        {activeSection === 'objetivos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Tus objetivos</h2><p>Ahorra con una meta clara y mide tu progreso.</p></div><button className="primary-button" onClick={() => setShowGoalForm(true)}>+ Crear objetivo</button></div>
          <GoalCalendar goals={goals} onEditGoal={setEditingGoal} />
          {goals.length === 0 ? <EmptyState text="Aún no tienes objetivos creados." /> : <div className="goal-list">{goals.map((goal) => <div className="goal-card" key={goal.id}><div className="panel-heading"><div><h2>{goal.name}</h2><p>{goal.deadline ? `Fecha límite: ${new Intl.DateTimeFormat('es-ES').format(new Date(`${goal.deadline}T12:00:00`))}` : 'Sin fecha límite'}</p></div><div className="goal-actions"><button className="contribute-button" onClick={() => setGoalActivity({ goal, tab: 'contribute' })}>+ Añadir dinero</button><button className="edit-button" onClick={() => setGoalActivity({ goal, tab: 'history' })}>Historial</button><button className="edit-button" onClick={() => setEditingGoal(goal)}>Editar</button><button className="delete-button" title="Eliminar" onClick={() => void handleDeleteGoal(goal)}>×</button></div></div><div className="goal-progress"><div style={{ width: `${Math.min(goal.savedAmount / goal.targetAmount * 100, 100)}%` }} /></div><div className="goal-values"><strong>{money.format(goal.savedAmount)}</strong><span>de {money.format(goal.targetAmount)}</span></div></div>)}</div>}
        </section>}

        {activeSection === 'bancos' && <BankingSection onSynced={() => void loadData()} />}

        {activeSection === 'ajustes' && <SettingsSection />}

      </main>

      {showForm && <TransactionModal categories={categories} initialType={transactionFormType ?? undefined} fixedType={transactionFormType !== null} onClose={() => setShowForm(false)} onSubmit={handleTransactionSubmit} />}
      {showCategoryForm && <Modal title="Nueva categoría" onClose={() => setShowCategoryForm(false)}><form className="modal-form" onSubmit={(event) => void handleCategorySubmit(event)}><label>Nombre de la categoría<input name="name" maxLength={80} required autoFocus placeholder="Ej. Viajes" /></label><button className="primary-button full" type="submit">Crear categoría</button></form></Modal>}
      {showPaymentForm && <PaymentModal categories={categories} onClose={() => setShowPaymentForm(false)} onSubmit={handlePaymentSubmit} />}
      {showGoalForm && <GoalModal onClose={() => setShowGoalForm(false)} onSubmit={handleGoalSubmit} />}
      {editingGoal && <GoalModal goal={editingGoal} onClose={() => setEditingGoal(null)} onSubmit={handleGoalUpdate} />}
      {goalActivity && <GoalContributionModal
        goal={goals.find((item) => item.id === goalActivity.goal.id) ?? goalActivity.goal}
        initialTab={goalActivity.tab}
        onClose={() => setGoalActivity(null)}
        onContribute={handleGoalContribution}
      />}
    </div>
  )
}

type AuthMode = 'login' | 'register' | 'forgot'

function AuthBrand() {
  return <div className="brand auth-brand"><span className="brand-mark">+</span><span>números</span></div>
}

function AuthScreen({ initialError, initialNotice, onAuthenticated }: { initialError: string; initialNotice: string; onAuthenticated: (user: AuthUser) => void }) {
  const [mode, setMode] = useState<AuthMode>('login')
  const [error, setError] = useState(initialError)
  const [notice, setNotice] = useState(initialNotice)
  const [loading, setLoading] = useState(false)

  function switchMode(next: AuthMode) {
    setMode(next)
    setError('')
    setNotice('')
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const email = String(form.get('email'))
    setLoading(true)
    setError('')
    setNotice('')
    try {
      if (mode === 'forgot') {
        await forgotPassword(email)
        setNotice('Si existe una cuenta con ese correo, te hemos enviado un enlace para restablecer la contraseña. Revisa también la carpeta de spam.')
        return
      }
      const authenticatedUser = mode === 'register'
        ? await register(String(form.get('name')), email, String(form.get('password')))
        : await login(email, String(form.get('password')))
      onAuthenticated(authenticatedUser)
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo completar la operación')
    } finally {
      setLoading(false)
    }
  }

  const title = mode === 'register' ? 'Crea tu cuenta' : mode === 'forgot' ? '¿Olvidaste tu contraseña?' : 'Bienvenido de nuevo'
  const subtitle = mode === 'register'
    ? 'Tu ID se generará automáticamente al registrarte.'
    : mode === 'forgot'
      ? 'Escribe tu correo y te enviaremos un enlace para elegir una nueva.'
      : 'Inicia sesión para ver tus movimientos.'
  const submitLabel = mode === 'register' ? 'Registrarme' : mode === 'forgot' ? 'Enviar enlace' : 'Iniciar sesión'

  return <main className="auth-page"><div className="auth-card">
    <AuthBrand />
    <h1>{title}</h1>
    <p className="auth-subtitle">{subtitle}</p>
    {error && <div className="alert">{error}</div>}
    {notice && <div className="auth-notice" role="status">{notice}</div>}
    <form className="modal-form" onSubmit={(event) => void handleSubmit(event)} key={mode}>
      {mode === 'register' && <label>Nombre<input name="name" maxLength={80} required autoFocus /></label>}
      <label>Correo electrónico<input name="email" type="email" autoComplete="email" required autoFocus={mode !== 'register'} /></label>
      {mode !== 'forgot' && <label>Contraseña<input name="password" type="password" autoComplete={mode === 'register' ? 'new-password' : 'current-password'} minLength={8} required /></label>}
      {mode === 'login' && <button type="button" className="auth-link" onClick={() => switchMode('forgot')}>¿Olvidaste tu contraseña?</button>}
      <button className="primary-button full" disabled={loading} type="submit">{loading ? 'Cargando...' : submitLabel}</button>
    </form>
    {mode === 'forgot'
      ? <button className="auth-switch" onClick={() => switchMode('login')}>Volver a iniciar sesión</button>
      : <button className="auth-switch" onClick={() => switchMode(mode === 'register' ? 'login' : 'register')}>{mode === 'register' ? 'Ya tengo una cuenta' : 'Crear una cuenta nueva'}</button>}
  </div></main>
}

function ResetPasswordScreen({ token, onDone }: { token: string; onDone: (notice: string) => void }) {
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const password = String(form.get('password'))
    if (password !== String(form.get('confirm'))) {
      setError('Las contraseñas no coinciden.')
      return
    }
    setLoading(true)
    setError('')
    try {
      await resetPassword(token, password)
      onDone('Tu contraseña se ha actualizado. Ya puedes iniciar sesión con la nueva.')
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo cambiar la contraseña')
    } finally {
      setLoading(false)
    }
  }

  return <main className="auth-page"><div className="auth-card">
    <AuthBrand />
    <h1>Elige una nueva contraseña</h1>
    <p className="auth-subtitle">Debe tener al menos 8 caracteres.</p>
    {error && <div className="alert">{error}</div>}
    <form className="modal-form" onSubmit={(event) => void handleSubmit(event)}>
      <label>Nueva contraseña<input name="password" type="password" autoComplete="new-password" minLength={8} maxLength={72} required autoFocus /></label>
      <label>Repite la contraseña<input name="confirm" type="password" autoComplete="new-password" minLength={8} maxLength={72} required /></label>
      <button className="primary-button full" disabled={loading} type="submit">{loading ? 'Guardando...' : 'Guardar contraseña'}</button>
    </form>
    <button className="auth-switch" onClick={() => onDone('')}>Volver a iniciar sesión</button>
  </div></main>
}

function SettingsSection() {
  const [settings, setSettings] = useState<NotificationSettings | null>(null)
  const [loadError, setLoadError] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let active = true
    getNotificationSettings()
      .then((loaded) => { if (active) setSettings(loaded) })
      .catch((requestError: unknown) => { if (active) setLoadError(errorMessage(requestError, 'No se pudieron cargar los ajustes.')) })
    return () => { active = false }
  }, [])

  async function save(next: NotificationSettings) {
    const previous = settings
    setSettings(next)
    setSaving(true)
    try {
      setSettings(await updateNotificationSettings(next))
      sileo.success({ title: 'Ajustes guardados' })
    } catch (requestError) {
      setSettings(previous)
      sileo.error({ title: 'No se pudieron guardar los ajustes', description: errorMessage(requestError, 'Inténtalo de nuevo.') })
    } finally {
      setSaving(false)
    }
  }

  if (loadError) return <section className="panel settings-page"><EmptyState text={loadError} /></section>
  if (!settings) return <section className="panel settings-page"><p className="calendar-empty">Cargando ajustes...</p></section>

  return <section className="panel settings-page">
    <div className="section-intro"><div><h2>Avisos por correo</h2><p>Se envían cada mañana a las 8:00 a <strong>{settings.email}</strong>.</p></div></div>
    {!settings.emailConfigured && <div className="alert settings-alert">El servidor todavía no tiene configurado el envío de correo: puedes guardar tus preferencias, pero no recibirás nada hasta que se configure.</div>}
    <label className="setting-row">
      <span><strong>Resumen diario</strong><small>Gastos e ingresos de ayer, acumulado del mes, saldos y pagos próximos.</small></span>
      <input type="checkbox" role="switch" checked={settings.dailySummary} disabled={saving} onChange={(event) => void save({ ...settings, dailySummary: event.target.checked })} />
    </label>
    <label className="setting-row">
      <span><strong>Alertas de pagos programados</strong><small>Unos días antes, el mismo día y, si es un pago único, cuando queda vencido. Si tienes el resumen activado, van dentro del resumen.</small></span>
      <input type="checkbox" role="switch" checked={settings.paymentAlerts} disabled={saving} onChange={(event) => void save({ ...settings, paymentAlerts: event.target.checked })} />
    </label>
    <label className="setting-row">
      <span><strong>Antelación de las alertas</strong><small>Cuántos días antes del pago quieres el primer aviso.</small></span>
      <select value={settings.alertDaysBefore} disabled={saving || !settings.paymentAlerts} onChange={(event) => void save({ ...settings, alertDaysBefore: Number(event.target.value) })}>
        {[1, 2, 3, 5, 7, 14].map((days) => <option key={days} value={days}>{days === 1 ? '1 día' : `${days} días`}</option>)}
      </select>
    </label>
  </section>
}

function UnsubscribeScreen({ link, onDone }: { link: { token: string; type: UnsubscribeType }; onDone: () => void }) {
  const [state, setState] = useState<'confirm' | 'saving' | 'done'>('confirm')
  const [error, setError] = useState('')
  const what = link.type === 'SUMMARY' ? 'el resumen diario' : link.type === 'ALERTS' ? 'las alertas de pagos' : 'todos los correos de avisos'

  async function confirm() {
    setState('saving')
    setError('')
    try {
      await unsubscribe(link.token, link.type)
      setState('done')
    } catch (requestError) {
      setError(errorMessage(requestError, 'No se pudo completar la baja.'))
      setState('confirm')
    }
  }

  return <main className="auth-page"><div className="auth-card">
    <AuthBrand />
    <h1>{state === 'done' ? 'Baja completada' : 'Dejar de recibir correos'}</h1>
    <p className="auth-subtitle">{state === 'done'
      ? `Ya no recibirás ${what}. Puedes volver a activarlo en Ajustes.`
      : `¿Quieres dejar de recibir ${what}?`}</p>
    {error && <div className="alert">{error}</div>}
    {state !== 'done' && <button className="primary-button full" disabled={state === 'saving'} onClick={() => void confirm()}>{state === 'saving' ? 'Guardando...' : 'Sí, darme de baja'}</button>}
    <button className="auth-switch" onClick={onDone}>Ir a la aplicación</button>
  </div></main>
}

function PaymentRow({ payment, onDelete }: { payment: ScheduledPayment; onDelete?: (payment: ScheduledPayment) => Promise<void> }) {
  const due = dueLabel(payment)
  return <div className="transaction-row">
    <span className="transaction-icon expense">◷</span>
    <div className="transaction-name"><strong>{payment.name}</strong><small>{payment.category} · {longDate.format(new Date(`${payment.nextOccurrence}T12:00:00`))} · {frequencyLabels[payment.frequency]} <span className={`due-tag ${due.tone}`}>{due.text}</span></small></div>
    <strong className="amount expense">{money.format(payment.amount)}</strong>
    {onDelete && <button className="delete-button" title="Eliminar" onClick={() => void onDelete(payment)}>×</button>}
  </div>
}

function UpcomingPaymentsPanel({ payments, onOpen, onCreate }: { payments: ScheduledPayment[]; onOpen: () => void; onCreate: () => void }) {
  const overdue = payments.filter((payment) => payment.overdue)
  const pending = payments.filter((payment) => !payment.overdue)
  const next7 = pending.filter((payment) => daysUntil(payment.nextOccurrence) <= 7)
  const next30 = pending.filter((payment) => daysUntil(payment.nextOccurrence) <= 30)
  const total = (items: ScheduledPayment[]) => items.reduce((sum, payment) => sum + payment.amount, 0)
  const shown = [...overdue, ...next7]

  return <section className="panel upcoming-panel">
    <div className="panel-heading"><div><h2>Próximos pagos</h2><p>Lo que tienes que pagar pronto</p></div><button className="text-button" onClick={onOpen}>Ver todos <span>→</span></button></div>
    {payments.length === 0
      ? <div className="upcoming-empty"><p>No tienes pagos programados.</p><button className="text-button" onClick={onCreate}>Programar un pago <span>＋</span></button></div>
      : <>
        <div className="upcoming-totals">
          <div className={`upcoming-total${overdue.length ? ' overdue' : ''}`}><span>Vencidos</span><strong>{money.format(total(overdue))}</strong><small>{overdue.length} {overdue.length === 1 ? 'pago' : 'pagos'}</small></div>
          <div className="upcoming-total"><span>Próximos 7 días</span><strong>{money.format(total(next7))}</strong><small>{next7.length} {next7.length === 1 ? 'pago' : 'pagos'}</small></div>
          <div className="upcoming-total"><span>Próximos 30 días</span><strong>{money.format(total(next30))}</strong><small>{next30.length} {next30.length === 1 ? 'pago' : 'pagos'}</small></div>
        </div>
        {shown.length === 0
          ? <p className="upcoming-calm">Nada vence en los próximos 7 días.</p>
          : <div className="transaction-list">{shown.map((payment) => <PaymentRow key={payment.id} payment={payment} />)}</div>}
      </>}
  </section>
}

function SourceFilter({ value, onChange }: { value: 'ALL' | TransactionSource; onChange: (value: 'ALL' | TransactionSource) => void }) {
  return <div className="filter-buttons source-filter" role="group" aria-label="Origen del dinero">
    <button className={value === 'ALL' ? 'selected' : ''} onClick={() => onChange('ALL')}>Todo</button>
    <button className={value === 'CASH' ? 'selected' : ''} onClick={() => onChange('CASH')}>Efectivo</button>
    <button className={value === 'BANK' ? 'selected' : ''} onClick={() => onChange('BANK')}>Banco</button>
  </div>
}

function TransactionRow({ transaction, onDelete }: { transaction: Transaction; onDelete: (transaction: Transaction) => Promise<void> }) {
  const tone = transaction.type.toLowerCase()
  const fromBank = transaction.source === 'BANK'
  return <div className="transaction-row">
    <span className={`transaction-icon ${tone}`}>{transaction.type === 'INCOME' ? '↗' : '↘'}</span>
    <div className="transaction-name"><strong>{transaction.description || transaction.category}</strong><small>{transaction.category} · {dateFormatter.format(new Date(transaction.occurredAt))} <span className={`source-tag ${fromBank ? 'bank' : 'cash'}`}>{sourceLabels[transaction.source]}</span></small></div>
    <strong className={`amount ${tone}`}>{transaction.type === 'INCOME' ? '+' : '-'}{money.format(transaction.amount)}</strong>
    {fromBank
      ? <span className="delete-button locked" title="Importado del banco: se actualiza al sincronizar">⛓</span>
      : <button className="delete-button" title="Eliminar" onClick={() => void onDelete(transaction)}>×</button>}
  </div>
}

function MoneyPanel({ summary, onConnectBank }: { summary: Summary; onConnectBank: () => void }) {
  const { balances, bySource } = summary
  const updated = balances.bankUpdatedAt
    ? `Actualizado ${new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(balances.bankUpdatedAt))}`
    : null
  const maxFlow = Math.max(...bySource.flatMap((item) => [item.income, item.expenses]), 1)

  return <section className="panel money-panel">
    <div className="panel-heading"><div><h2>Tu dinero</h2><p>Efectivo y banco por separado, y todo junto</p></div><span className="panel-icon">€</span></div>
    <div className="money-balances">
      <div className="money-balance"><span>Efectivo</span><strong>{money.format(balances.cash)}</strong><small>Según tus movimientos en efectivo</small></div>
      <div className="money-balance">
        <span>Banco</span>
        {balances.bank === null
          ? <><strong>—</strong><button className="text-button" onClick={onConnectBank}>Vincula y sincroniza tu banco <span>→</span></button></>
          : <><strong>{money.format(balances.bank)}</strong><small>{updated}</small></>}
      </div>
      <div className="money-balance total"><span>Total</span><strong>{money.format(balances.total)}</strong><small>{balances.bank === null ? 'Solo efectivo' : 'Efectivo + banco'}</small></div>
    </div>
    <div className="money-split">
      <p className="eyebrow">ESTE MES POR ORIGEN</p>
      {bySource.map((item) => <div className="money-split-row" key={item.source}>
        <strong>{sourceLabels[item.source]}</strong>
        <div className="money-split-bars">
          <div className="bar-track"><div className="bar-fill income" style={{ width: `${(item.income / maxFlow) * 100}%` }} /></div>
          <div className="bar-track"><div className="bar-fill expense" style={{ width: `${(item.expenses / maxFlow) * 100}%` }} /></div>
        </div>
        <div className="money-split-values"><span className="amount income">+{money.format(item.income)}</span><span className="amount expense">-{money.format(item.expenses)}</span></div>
      </div>)}
    </div>
  </section>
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

function GoalContributionModal({
  goal,
  initialTab,
  onClose,
  onContribute,
}: {
  goal: Goal
  initialTab: 'contribute' | 'history'
  onClose: () => void
  onContribute: (goalId: string, amount: number, note: string) => Promise<AddGoalContributionResult>
}) {
  const [tab, setTab] = useState(initialTab)
  const [amount, setAmount] = useState('')
  const [note, setNote] = useState('')
  const [history, setHistory] = useState<GoalContribution[]>([])
  const [historyLoading, setHistoryLoading] = useState(true)
  const [historyError, setHistoryError] = useState('')
  const [historyAttempt, setHistoryAttempt] = useState(0)
  const [saving, setSaving] = useState(false)
  const [formError, setFormError] = useState('')
  const remaining = Math.max(goal.targetAmount - goal.savedAmount, 0)
  const progress = Math.min(goal.savedAmount / goal.targetAmount * 100, 100)
  const presets = Array.from(new Set([5, 10, 25, remaining].filter((value) => value > 0).map((value) => Math.min(value, remaining))))

  useEffect(() => {
    let active = true
    setHistoryLoading(true)
    setHistoryError('')
    getGoalContributions(goal.id).then((entries) => {
      if (active) setHistory(entries)
    }).catch((requestError: unknown) => {
      if (active) setHistoryError(errorMessage(requestError, 'No se pudo cargar el historial.'))
    }).finally(() => {
      if (active) setHistoryLoading(false)
    })
    return () => { active = false }
  }, [goal.id, historyAttempt])

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setFormError('')
    try {
      const result = await onContribute(goal.id, Number(amount), note)
      setHistory((current) => [result.contribution, ...current])
      setHistoryError('')
      setHistoryAttempt((attempt) => attempt + 1)
      setAmount('')
      setNote('')
    } catch (requestError) {
      setFormError(errorMessage(requestError, 'No se pudo añadir la aportación.'))
    } finally {
      setSaving(false)
    }
  }

  return <Modal title={goal.name} onClose={onClose} className="goal-activity-modal">
    <div className="goal-contribution-content">
      <div className="contribution-overview">
        <div className="contribution-overview-label"><span>Progreso del objetivo</span><strong>{Math.round(progress)}%</strong></div>
        <div className="goal-progress"><div style={{ width: `${progress}%` }} /></div>
        <div className="goal-values"><strong>{money.format(goal.savedAmount)}</strong><span>de {money.format(goal.targetAmount)}</span></div>
        <p>{remaining > 0 ? `Faltan ${money.format(remaining)} para completar esta meta.` : '¡Objetivo completado!'}</p>
      </div>
      <div className="goal-activity-tabs">
        <button className={tab === 'contribute' ? 'selected' : ''} onClick={() => setTab('contribute')}>Añadir dinero</button>
        <button className={tab === 'history' ? 'selected' : ''} onClick={() => setTab('history')}>Historial ({history.length})</button>
      </div>
      {tab === 'contribute' ? remaining === 0
        ? <p className="goal-complete-message">Esta meta ya alcanzó el importe objetivo. Edita el objetivo si quieres aumentarlo.</p>
        : <form className="modal-form contribution-form" onSubmit={(event) => void handleSubmit(event)}>
          <label>¿Cuánto quieres aportar? (€)<input autoFocus name="amount" type="number" min="0.01" max={remaining} step="0.01" required value={amount} onChange={(event) => setAmount(event.target.value)} placeholder="0,00" /></label>
          <div className="contribution-presets">{presets.map((preset) => <button key={preset} type="button" onClick={() => setAmount(preset.toFixed(2))}>{preset === remaining ? 'Completar' : `+${money.format(preset)}`}</button>)}</div>
          <label>Nota (opcional)<input maxLength={255} value={note} onChange={(event) => setNote(event.target.value)} placeholder="Ej. Ahorro de este mes" /></label>
          {formError && <p className="contribution-error" role="alert">{formError}</p>}
          <button className="primary-button full" type="submit" disabled={saving}>{saving ? 'Guardando...' : 'Añadir aportación'}</button>
        </form>
      : <div className="contribution-history">
        {historyLoading ? <p className="calendar-empty">Cargando historial...</p>
          : historyError ? <div className="history-load-error"><p>{historyError}</p><button className="edit-button" onClick={() => setHistoryAttempt((attempt) => attempt + 1)}>Reintentar</button></div>
          : history.length === 0 ? <p className="calendar-empty">Aún no hay aportaciones registradas para este objetivo.</p>
          : history.map((entry) => <div className="contribution-entry" key={entry.id}>
            <span className="contribution-entry-icon">↗</span>
            <div><strong>{entry.note || 'Aportación'}</strong><small>{new Intl.DateTimeFormat('es-ES', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(entry.contributedAt))}</small></div>
            <strong className="contribution-entry-amount">+{money.format(entry.amount)}</strong>
          </div>)}
      </div>}
    </div>
  </Modal>
}

function GoalModal({ goal, onClose, onSubmit }: { goal?: Goal; onClose: () => void; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<void> }) {
  return <Modal title={goal ? 'Editar objetivo' : 'Crear objetivo'} onClose={onClose}><form className="modal-form" onSubmit={(event) => void onSubmit(event)}>
    <label>Nombre del objetivo<input name="name" maxLength={120} required autoFocus placeholder="Ej. Viaje de verano" defaultValue={goal?.name ?? ''} /></label>
    <div className="form-grid"><label>Importe objetivo (€)<input name="targetAmount" type="number" min="0.01" step="0.01" required defaultValue={goal?.targetAmount} /></label>{goal
      ? <label>Ahorro acumulado (€)<input type="number" value={goal.savedAmount} readOnly /><input name="savedAmount" type="hidden" defaultValue={goal.savedAmount} /></label>
      : <label>Ahorro inicial (€)<input name="savedAmount" type="number" min="0" step="0.01" defaultValue={0} /></label>}</div>
    {goal && <p className="goal-edit-hint">Añade dinero desde la meta para conservar el historial de aportaciones.</p>}
    <label>Fecha límite (opcional)<input name="deadline" type="date" defaultValue={goal?.deadline ?? ''} /></label>
    <button className="primary-button full" type="submit">{goal ? 'Guardar cambios' : 'Crear objetivo'}</button>
  </form></Modal>
}

function EmptyState({ text }: { text: string }) {
  return <div className="empty-state"><span>○</span><p>{text}</p></div>
}

function Modal({ title, onClose, children, className = '' }: { title: string; onClose: () => void; children: React.ReactNode; className?: string }) {
  return <div className="modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}><div className={`modal ${className}`}><div className="modal-heading"><h2>{title}</h2><button onClick={onClose} aria-label="Cerrar">×</button></div>{children}</div></div>
}

export default App
