/**
 * Static utility helper providing time parsing, format validation,
 * and duration calculations.
 */
public class TimeUtil {

    /**
     * Parses a 24-hour time string ("HH:MM") into the number of minutes since midnight.
     * Includes strict format validation to prevent erroneous entries.
     *
     * @param time formatted time string, e.g. "09:30" or "18:05"
     * @return minutes from midnight (0 to 1439)
     * @throws InvalidInputException if the format is invalid or values are out of range
     */
    public static int toMinutes(String time) throws InvalidInputException {
        time = time.trim();

        // Must contain exactly one colon separator
        int colonPos = time.indexOf(':');
        if (colonPos == -1 || colonPos != time.lastIndexOf(':')) {
            throw new InvalidInputException("Time must be in HH:MM format, e.g. 09:30 or 18:05");
        }

        String hourPart = time.substring(0, colonPos);
        String minPart  = time.substring(colonPos + 1);

        // Hour: 1-2 digits, Minute: exactly 2 digits
        if (hourPart.length() < 1 || hourPart.length() > 2 || minPart.length() != 2) {
            throw new InvalidInputException("Time must be in HH:MM format, e.g. 09:30 or 18:05");
        }

        // Verify all characters are digits
        for (int i = 0; i < hourPart.length(); i++) {
            if (!Character.isDigit(hourPart.charAt(i))) {
                throw new InvalidInputException("Time must be in HH:MM format, e.g. 09:30 or 18:05");
            }
        }
        for (int i = 0; i < minPart.length(); i++) {
            if (!Character.isDigit(minPart.charAt(i))) {
                throw new InvalidInputException("Time must be in HH:MM format, e.g. 09:30 or 18:05");
            }
        }

        int h = Integer.parseInt(hourPart);
        int m = Integer.parseInt(minPart);

        // Boundary check: 00:00 to 23:59
        if (h > 23 || m > 59) {
            throw new InvalidInputException("Hour must be 0-23 and minutes 0-59");
        }
        return h * 60 + m;
    }

    /**
     * Calculates the duration in minutes between entry and exit times.
     * Handles overnight parking: if exit minutes < entry minutes, wraps over 24 hours (1440 min).
     */
    public static int duration(int entryMin, int exitMin) {
        int d = exitMin - entryMin;
        if (d < 0) d += 24 * 60; // Overnight transition
        return d;
    }

    /**
     * Computes billable hours. Any fraction of an hour is rounded up to a full hour.
     * Minimum charge is 1 hour.
     */
    public static int chargeableHours(int minutes) {
        int hours = (int) Math.ceil(minutes / 60.0);
        return Math.max(hours, 1);
    }

    /**
     * Formats total minutes into readable "X hr Y min" string.
     */
    public static String format(int minutes) {
        return (minutes / 60) + " hr " + (minutes % 60) + " min";
    }
}
