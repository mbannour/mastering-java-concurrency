/**
 * Three ways of turning the digits of a Content-Length into a number, on five inputs, with a
 * body limit of 16,384 bytes. Written for this edition.
 */
public class LengthLab {
  static final int BODY_LIMIT = 16384;

  static String parseInt(String digits) {
    try {
      return Integer.toString(Integer.parseInt(digits));
    } catch (NumberFormatException e) {
      return "NumberFormatException";
    }
  }

  /** Accumulates into an int, then checks the limit: the check runs on a number that may have wrapped. */
  static String checkedAfter(String digits) {
    int n = 0;
    for (int i = 0; i < digits.length(); i++) n = n * 10 + (digits.charAt(i) - '0');
    return n + "   " + (n <= BODY_LIMIT ? "accepted" : "refused");
  }

  /** Checks before each step whether the next one could pass the limit, so it never overflows. */
  static String checkedBefore(String digits) {
    int n = 0;
    for (int i = 0; i < digits.length(); i++) {
      int d = digits.charAt(i) - '0';
      if (n > (BODY_LIMIT - d) / 10) return "refused";
      n = n * 10 + d;
    }
    return n + "   accepted";
  }

  public static void main(String[] args) {
    for (String digits : new String[] {"5", "16384", "16385", "4294967301", "99999999999999999999"}) {
      System.out.println("Content-Length: " + digits);
      System.out.printf("   %-24s-> %s%n", "Integer.parseInt", parseInt(digits));
      System.out.printf("   %-24s-> %s%n", "digits, checked after", checkedAfter(digits));
      System.out.printf("   %-24s-> %s%n", "digits, checked before", checkedBefore(digits));
    }
  }
}
