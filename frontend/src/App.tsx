import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react'
import {
  createCategory,
  createTransaction,
  deleteTransaction,
  getCategories,
  getSummary,
  getTransactions,
  login,
  register,
} from './api'
import type { AuthUser, Category, CreateTransaction, Summary, Transaction, TransactionType } from './types'

const money = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' })
const dateFormatter = new Intl.DateTimeFormat('es-ES', { day: '2-digit', month: 'short' })

function rangeDates() {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  const end = new Date(now.getFullYear(), now.getMonth() + 1, 1)
  return { from: start.toISOString(), to: end.toISOString() }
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
  const [period, setPeriod] = useState(rangeDates)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [showCategoryForm, setShowCategoryForm] = useState(false)
  const [showAllTransactions, setShowAllTransactions] = useState(false)
  const [activeSection, setActiveSection] = useState<'resumen' | 'movimientos' | 'categorias'>('resumen')
  const [transactionFilter, setTransactionFilter] = useState<'ALL' | TransactionType>('ALL')
  const [transactionSearch, setTransactionSearch] = useState('')

  const loadData = useCallback(async () => {
    if (!userId) return
    setLoading(true)
    setError('')
    try {
      const [loadedTransactions, loadedCategories, loadedSummary] = await Promise.all([
        getTransactions(userId),
        getCategories(userId),
        getSummary(userId, period.from, period.to),
      ])
      setTransactions(loadedTransactions)
      setCategories(loadedCategories)
      setSummary(loadedSummary)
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
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo guardar el movimiento')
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
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo crear la categoría')
    }
  }

  async function handleDelete(transaction: Transaction) {
    if (!window.confirm('¿Eliminar este movimiento?')) return
    try {
      await deleteTransaction(userId, transaction.id)
      await loadData()
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'No se pudo eliminar el movimiento')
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
        </nav>
        <div className="sidebar-bottom">
          <div className="tip-card"><span className="tip-icon">✦</span><strong>Pequeños pasos</strong><p>Registrar tus gastos es el primer paso para tener el control.</p></div>
          <div className="profile"><span className="avatar">{user.name.slice(0, 1).toUpperCase()}</span><div><strong>{user.name}</strong><small>{user.email}</small></div><button className="logout-button" onClick={logout}>Salir</button></div>
        </div>
      </aside>

      <main className="content">
        <header className="topbar">
          <div><p className="eyebrow">TU ESPACIO FINANCIERO</p><h1>{activeSection === 'movimientos' ? 'Movimientos' : activeSection === 'categorias' ? 'Categorías' : 'Resumen'}</h1></div>
          <div className="header-actions">
            <div className="user-field"><span>Sesión iniciada</span><strong>{user.name}</strong></div>
            <button className="primary-button" onClick={() => setShowForm(true)}>+ Añadir movimiento</button>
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
            <button className="quick-action" onClick={() => setShowForm(true)}><span className="action-icon purple">＋</span><span><strong>Registrar gasto</strong><small>Añade una nueva salida</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => setShowForm(true)}><span className="action-icon green">↗</span><span><strong>Registrar ingreso</strong><small>Actualiza tus entradas</small></span><b>›</b></button>
            <button className="quick-action" onClick={() => setShowCategoryForm(true)}><span className="action-icon yellow">⊞</span><span><strong>Nueva categoría</strong><small>Personaliza tus gastos</small></span><b>›</b></button>
          </div>
        </section>}

        {activeSection === 'resumen' && <section className="panel transactions-panel" id="movimientos">
          <div className="panel-heading"><div><h2>Movimientos</h2><p>Consulta y gestiona todas tus operaciones</p></div><button className="text-button" onClick={() => setShowForm(true)}>Añadir <span>＋</span></button></div>
          {transactions.length === 0 && !loading ? <EmptyState text="Todavía no tienes movimientos registrados." /> : <div className="transaction-list">{transactions.slice(0, showAllTransactions ? undefined : 6).map((transaction) => <div className="transaction-row" key={transaction.id}><span className={`transaction-icon ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '↗' : '↘'}</span><div className="transaction-name"><strong>{transaction.description || transaction.category}</strong><small>{transaction.category} · {dateFormatter.format(new Date(transaction.occurredAt))}</small></div><strong className={`amount ${transaction.type.toLowerCase()}`}>{transaction.type === 'INCOME' ? '+' : '-'}{money.format(transaction.amount)}</strong><button className="delete-button" title="Eliminar" onClick={() => void handleDelete(transaction)}>×</button></div>)}</div>}
          {transactions.length > 6 && <button className="text-button list-toggle" onClick={() => setShowAllTransactions((current) => !current)}>{showAllTransactions ? 'Mostrar menos' : `Ver todos (${transactions.length})`} <span>{showAllTransactions ? '↑' : '→'}</span></button>}
        </section>}

        {activeSection === 'resumen' && <section className="panel categories-panel" id="categorias">
          <div className="panel-heading"><div><h2>Categorías</h2><p>Distribución de tus gastos por categoría</p></div><button className="text-button" onClick={() => setShowCategoryForm(true)}>Añadir <span>＋</span></button></div>
          {expenseCategories.length === 0 && !loading ? <EmptyState text="Aún no hay gastos categorizados en este periodo." /> : <CategoryChart items={expenseCategories} />}
          <div className="category-chips">{categories.map((category) => <span className={category.defaultCategory ? 'category-chip' : 'category-chip custom'} key={category.id}>{category.name}</span>)}</div>
        </section>}

        {activeSection === 'movimientos' && <section className="panel transactions-page">
          <div className="section-intro"><div><h2>Todos tus movimientos</h2><p>Revisa, busca y gestiona tus ingresos y gastos.</p></div><button className="primary-button" onClick={() => setShowForm(true)}>+ Añadir movimiento</button></div>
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

        <footer>Modo de pruebas · Conectado a <code>localhost:8080</code></footer>
      </main>

      {showForm && <TransactionModal categories={categories} onClose={() => setShowForm(false)} onSubmit={handleTransactionSubmit} />}
      {showCategoryForm && <Modal title="Nueva categoría" onClose={() => setShowCategoryForm(false)}><form className="modal-form" onSubmit={(event) => void handleCategorySubmit(event)}><label>Nombre de la categoría<input name="name" maxLength={80} required autoFocus placeholder="Ej. Viajes" /></label><button className="primary-button full" type="submit">Crear categoría</button></form></Modal>}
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

function TransactionModal({ categories, onClose, onSubmit }: { categories: Category[]; onClose: () => void; onSubmit: (event: FormEvent<HTMLFormElement>) => Promise<void> }) {
  const [type, setType] = useState<TransactionType>('EXPENSE')
  const incomeCategories = ['Salario', 'Freelance', 'Inversiones', 'Otros ingresos']
  const options = type === 'INCOME' ? incomeCategories : categories.map((category) => category.name)

  return <Modal title={type === 'INCOME' ? 'Añadir ingreso' : 'Añadir gasto'} onClose={onClose}>
    <form className={`modal-form transaction-form ${type.toLowerCase()}`} onSubmit={(event) => void onSubmit(event)}>
      <label>Tipo<select name="type" value={type} onChange={(event) => setType(event.target.value as TransactionType)}><option value="EXPENSE">Gasto</option><option value="INCOME">Ingreso</option></select></label>
      <div className="form-grid"><label>Importe (€)<input name="amount" type="number" min="0.01" step="0.01" required placeholder="0,00" /></label><label>Fecha<input name="date" type="date" required defaultValue={new Date().toISOString().slice(0, 10)} /></label></div>
      <label>{type === 'INCOME' ? 'Origen del ingreso' : 'Categoría'}<select name="category" required>{options.map((option) => <option key={option} value={option}>{option}</option>)}</select></label>
      <label>Descripción<input name="description" maxLength={255} placeholder={type === 'INCOME' ? 'Ej. Nómina mensual' : 'Ej. Compra semanal'} /></label>
      <button className="primary-button full" type="submit">{type === 'INCOME' ? 'Guardar ingreso' : 'Guardar gasto'}</button>
    </form>
  </Modal>
}

function EmptyState({ text }: { text: string }) {
  return <div className="empty-state"><span>○</span><p>{text}</p></div>
}

function Modal({ title, onClose, children }: { title: string; onClose: () => void; children: React.ReactNode }) {
  return <div className="modal-backdrop" onMouseDown={(event) => event.target === event.currentTarget && onClose()}><div className="modal"><div className="modal-heading"><h2>{title}</h2><button onClick={onClose} aria-label="Cerrar">×</button></div>{children}</div></div>
}

export default App
