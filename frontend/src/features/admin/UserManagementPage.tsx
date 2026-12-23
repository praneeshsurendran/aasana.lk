import { useState } from 'react'
import { toast } from 'sonner'
import { DataTable, Pagination } from '../../components/organisms/DataTable'
import { Spinner } from '../../components/atoms/Spinner'
import { useRoleUpdate, useUsers } from '../../queries/useTicketAuditQueries'
import { roleNames } from '../../utils/constants'
import type { Role } from '../../types/auth.types'

export default function UserManagementPage() {
  const [page, setPage] = useState(0)
  const users = useUsers(page)
  const changeRole = useRoleUpdate()
  const assignable = ['ROLE_ATTENDEE', 'ROLE_ORGANIZER', 'ROLE_VENUE_STAFF'] as const
  return <>
    <div className="page-heading"><h1>User management</h1><p>Review accounts and change attendee, organizer and venue staff access.</p></div>
    {users.isPending ? <Spinner /> : users.isError ? <p className="error-box" role="alert">{users.error.message}</p> : <DataTable rows={users.data.content} columns={[
      { label: 'Name', cell: row => <strong>{row.fullName}</strong> },
      { label: 'Email', cell: row => row.email },
      { label: 'Account', cell: row => row.enabled ? 'Active' : 'Disabled' },
      { label: 'Role', cell: row => row.role === 'ROLE_ADMIN' ? roleNames[row.role] : <select className="field-input"
        aria-label={`Role for ${row.fullName}`} value={row.role} disabled={changeRole.isPending} onChange={event =>
          changeRole.mutate({ id: row.id, role: event.target.value as Role },
            { onSuccess: () => toast.success('Role updated.'), onError: error => toast.error(error.message) })}>
        {assignable.map(role => <option key={role} value={role}>{roleNames[role]}</option>)}
      </select> },
    ]} />}
    <Pagination result={users.data} busy={users.isPlaceholderData} onChange={setPage} label="User pages" />
  </>
}
