export type TransactionType = 'INCOME' | 'EXPENSE'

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

export interface Summary {
  from: string
  to: string
  totalIncome: number
  totalExpenses: number
  balance: number
  byCategory: CategoryTotal[]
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
}

export interface CreateScheduledPayment {
  name: string
  amount: number
  category: string
  nextDueDate: string
  frequency: PaymentFrequency
}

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
  accounts: BankAccount[]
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
