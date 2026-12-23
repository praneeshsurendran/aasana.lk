export interface SalesTotals { bookings: number; tickets: number; revenue: number }
export interface PeakHour { date: string; hour: number; totals: SalesTotals }
export interface EventSales {
  eventId: string; eventTitle: string; zone: string; from: string; through: string;
  totals: SalesTotals;
  peakHour: PeakHour | null;
  peakRevenueHour: PeakHour | null;
  daily: { date: string; totals: SalesTotals }[];
  hourly: { hour: number; totals: SalesTotals }[];
}
