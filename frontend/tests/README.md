# Frontend tests

Run these commands from `frontend/` after `npm ci`.

| Suite | Location | Command | Coverage |
| --- | --- | --- | --- |
| Unit | `tests/unit/` | `npm run test:unit` | Checkout idempotency in Node |
| Components | `tests/components/` | `npm run test:components` | Seat selection, hold countdown, and role guards in jsdom |
| Integration | `tests/integration/` | `npm run test:integration` | The seat-hold query and partial hold cleanup with a mocked API |
| All suites | `tests/` | `npm test` | All three projects, as run in CI |

To run a single file, pass its path to the suite command.

```sh
npm run test:components -- tests/components/organisms/InteractiveSeatMap.test.tsx
```

Place new tests in the matching suite and group them by feature or source module. The jsdom suites share React Testing Library cleanup through `tests/setup/dom.ts`. These suites run without starting the backend or Vite.
