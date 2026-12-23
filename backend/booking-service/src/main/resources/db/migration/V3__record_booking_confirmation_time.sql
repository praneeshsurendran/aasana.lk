ALTER TABLE bookings ADD COLUMN confirmed_at TIMESTAMPTZ;

UPDATE bookings AS booking
SET confirmed_at = COALESCE((
    SELECT message.created_at
    FROM booking_outbox AS message
    WHERE message.booking_id = booking.id AND message.event_type = 'BookingConfirmedEvent'
), booking.created_at)
WHERE booking.status = 'CONFIRMED';

CREATE INDEX bookings_event_confirmed_idx ON bookings (event_id, confirmed_at)
    WHERE status = 'CONFIRMED';
