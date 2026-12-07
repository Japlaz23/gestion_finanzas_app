export type TransactionType = 'INCOME' | 'EXPENSE'

/** Origen del dinero: efectivo registrado a mano o movimiento importado del banco. */
export type TransactionSource = 'CASH' | 'BANK'

export interface AuthUser {
  id: string
  name: string
  email: string
}

export interface Transaction {
  id: string
  type: TransactionType
  amount: number
  category: string
  description: string | null
  occurredAt: string
  source: TransactionSource
}

export interface Category {
  id: string
  name: string
  defaultCategory: boolean
}

export interface CategoryTotal {
  category: string
  type: TransactionType
  total: number
}

export interface SourceTotal {
  source: TransactionSource
  income: number
  expenses: number
  balance: number
}

export interface Balances {
  /** Ingresos menos gastos en efectivo registrados desde siempre. */
  cash: number
  /** Saldo del banco en la última sincronización; null si nunca se ha sincronizado. */
  bank: number | null
  total: number
  bankUpdatedAt: string | null
}

export interface Summary {
  from: string
  to: string
  source: TransactionSource | null
  totalIncome: number
  totalExpenses: number
  balance: number
  byCategory: CategoryTotal[]
  bySource: SourceTotal[]
  balances: Balances
}

export interface CreateTransaction {
  type: TransactionType
  amount: number
  category: string
  description: string
  occurredAt: string
}

export type PaymentFrequency = 'ONCE' | 'WEEKLY' | 'MONTHLY'

export interface ScheduledPayment {
  id: string
  name: string
  amount: number
  category: string
  nextDueDate: string
  frequency: PaymentFrequency
  /** Fecha del siguiente pago a partir de hoy (los recurrentes se repiten desde nextDueDate). */
  nextOccurrence: string
  /** Pago único cuya fecha ya pasó. */
  overdue: boolean
}

export interface CreateScheduledPayment {
  name: string
  amount: number
  category: string
  nextDueDate: string
  frequency: PaymentFrequency
}

export interface NotificationSettings {
  dailySummary: boolean
  paymentAlerts: boolean
  alertDaysBefore: number
  /** Correo al que se envían los avisos. */
  email: string
  /** false si el servidor no tiene proveedor de correo configurado. */
  emailConfigured: boolean
}

export type UnsubscribeType = 'SUMMARY' | 'ALERTS' | 'ALL'

export interface Goal {
  id: string
  name: string
  targetAmount: number
  savedAmount: number
  deadline: string | null
}

export interface GoalContribution {
  id: string
  amount: number
  note: string | null
  contributedAt: string
}

export interface AddGoalContributionResult {
  goal: Goal
  contribution: GoalContribution
}

export interface CreateGoal {
  name: string
  targetAmount: number
  savedAmount: number
  deadline: string
}

export interface UpdateGoal {
  name: string
  targetAmount: number
  savedAmount: number
  deadline: string
}

export interface BankAspsp {
  name: string
  country: string
}

export interface BankBalance {
  name: string
  amount: string
  currency: string
  type: string
  referenceDate: string | null
}

export interface BankAccount {
  uid: string
  name: string
  currency: string
  maskedAccountId: string
  balances: BankBalance[]
}

export interface BankConnection {
  id: string
  aspspName: string
  country: string
  accessValidUntil: string
  lastSyncedAt: string | null
  accounts: BankAccount[]
}

export interface BankSyncResult {
  imported: number
  alreadyImported: number
  ignored: number
  accounts: number
  syncedAt: string
}

export interface BankTransaction {
  id: string
  amount: string
  currency: string
  direction: string
  description: string
  bookingDate: string
  status: string
}
