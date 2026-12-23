export interface ProblemDetail { title?: string; detail?: string; status?: number; correlationId?: string; code?: string }
export class ApiError extends Error {
  constructor(readonly status: number, detail: string, readonly correlationId?: string) {
    super(correlationId ? `${detail} (reference ${correlationId})` : detail)
    this.name = 'ApiError'
  }
}
