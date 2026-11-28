import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// Standalone tests for HeapSort and UrlQueueServer.
public final class NetScopeTests {
    private static int testsRun;
    private static int testsPassed;

    private NetScopeTests() {}

    public static void main(String[] args) throws Exception {
        testHeapSortLowestResults();
        testHeapSortDoesNotChangeInput();
        testHeapSortLimitEdges();
        testUrlLengthScoreBands();
        testWebUrlValidation();
        testTldScoring();
        testMaximumScoreUrl();
        testSeveralUrlKinds();
        testStringQueue();

        System.out.println("Tests passed: " + testsPassed + "/" + testsRun);
        if (testsPassed != testsRun) {
            throw new AssertionError("One or more NetScope tests failed.");
        }
    }

    // Verifies that the heap returns the three smallest scores in ascending order.
    // This protects the popup's lowest-three URL feature from selecting wrong results.
    private static void testHeapSortLowestResults() {
        List<HeapSort.ScoredUrl> input = Arrays.asList(
                scored("https://one.example.com", 11),
                scored("https://two.example.com", 2),
                scored("https://three.example.com", 18),
                scored("https://four.example.com", 7),
                scored("https://five.example.com", 1));

        List<HeapSort.ScoredUrl> lowest =
                HeapSort.getLowestScoringUrls(input, 3);

        assertEquals(Arrays.asList(1, 2, 7),
                Arrays.asList(
                        lowest.get(0).getScore(),
                        lowest.get(1).getScore(),
                        lowest.get(2).getScore()),
                "HeapSort should return the three lowest scores in ascending order");
    }

    // Verifies that sorting copies the input instead of mutating its list order.
    // This is useful because the server may later format the complete original result set.
    private static void testHeapSortDoesNotChangeInput() {
        List<HeapSort.ScoredUrl> input = new ArrayList<>(Arrays.asList(
                scored("https://first.example.com", 9),
                scored("https://second.example.com", 3),
                scored("https://third.example.com", 6)));
        List<HeapSort.ScoredUrl> before = new ArrayList<>(input);

        HeapSort.getLowestScoringUrls(input, 2);

        assertEquals(before, input,
                "HeapSort should not change the caller's input list");
    }

    // Verifies zero, oversized, and negative heap limits.
    // These edge cases prevent unexpected extra items or invalid limit behavior.
    private static void testHeapSortLimitEdges() {
        List<HeapSort.ScoredUrl> input = Arrays.asList(
                scored("https://one.example.com", 4),
                scored("https://two.example.com", 8));

        assertEquals(0, HeapSort.getLowestScoringUrls(input, 0).size(),
                "A zero limit should return no results");
        assertEquals(2, HeapSort.getLowestScoringUrls(input, 20).size(),
                "A limit larger than the input should return every result");

        boolean rejectedNegative = false;
        try {
            HeapSort.getLowestScoringUrls(input, -1);
        } catch (IllegalArgumentException error) {
            rejectedNegative = true;
        }
        assertTrue(rejectedNegative,
                "HeapSort should reject a negative limit");
    }

    // Verifies all URL-length score boundaries.
    // This keeps the length feature predictable for both short and very long URLs.
    private static void testUrlLengthScoreBands() throws Exception {
        Method method = privateStaticMethod(
                "getUrlLengthPoints", int.class);

        assertEquals(1, invokeMethod(method, null, 55),
                "55-character URLs should receive 1 point");
        assertEquals(2, invokeMethod(method, null, 56),
                "56-character URLs should receive 2 points");
        assertEquals(3, invokeMethod(method, null, 76),
                "76-character URLs should receive 3 points");
        assertEquals(4, invokeMethod(method, null, 101),
                "101-character URLs should receive 4 points");
        assertEquals(5, invokeMethod(method, null, 151),
                "151-character URLs should receive 5 points");
    }

    // Verifies accepted HTTP(S) hosts and rejects malformed or unsupported addresses.
    // The queue must not accept JavaScript, FTP, or hostless strings.
    private static void testWebUrlValidation() throws Exception {
        Method method = privateStaticMethod(
                "isWebUrl", String.class);

        assertTrue((Boolean) invokeMethod(method, null,
                        "https://www.example.com/page"),
                "HTTPS addresses with hosts should be accepted");
        assertTrue((Boolean) invokeMethod(method, null,
                        "http://example.org"),
                "HTTP addresses with hosts should be accepted");
        assertFalse((Boolean) invokeMethod(method, null,
                        "ftp://example.com/file"),
                "FTP addresses should be rejected");
        assertFalse((Boolean) invokeMethod(method, null,
                        "javascript:alert(1)"),
                "JavaScript addresses should be rejected");
        assertFalse((Boolean) invokeMethod(method, null,
                        "https:///missing-host"),
                "Hostless HTTP addresses should be rejected");
    }

    // Verifies known TLD points, unknown-TLD defaults, and the .zip suspicious TLD.
    // TLD scoring is one of the analyzer's clearest and most reviewable signals.
    private static void testTldScoring() throws Exception {
        Method tldMethod = privateStaticMethod(
                "getTopLevelDomain", String.class);
        Method pointsMethod = privateStaticMethod(
                "getTldPoints", String.class);

        assertEquals(".edu", invokeMethod(tldMethod, null,
                        "https://www.example.edu/course"),
                "The analyzer should find the final .edu TLD");
        assertEquals(".zip", invokeMethod(tldMethod, null,
                        "https://files.example.zip/download"),
                "The analyzer should find the final .zip TLD");
        assertEquals(5, invokeMethod(pointsMethod, null, ".zip"),
                "The .zip TLD should receive 5 points");
        assertEquals(2, invokeMethod(pointsMethod, null, ".museum"),
                "Unlisted TLDs should receive the default 2 points");
    }

    // Uses one URL rich in risky keywords and suspicious TLD signals.
    // The result should reach the analyzer's 20-point maximum, useful for capping tests.
    private static void testMaximumScoreUrl() throws Exception {
        String url = "https://login-signin-verify-secure-update-account-password-recover-locked-urgent"
                + "-alert-expired-overdue-limited-billing-invoice-payment-refund-delivery-tracking"
                + "-support-free-bonus-claim-download-install-upgrade-activate-register.example.zip";

        HeapSort.ScoredUrl result = analyzeUrl(url);

        assertEquals(20, result.getScore(),
                "A highly suspicious URL should reach the maximum 20-point score");
        assertTrue(result.getFlags().contains("TLD .zip +5"),
                "Maximum-score test should include the .zip TLD flag");
    }

    // Covers benign, medium-risk, and suspicious URL shapes in one scoring test.
    // It demonstrates why the analyzer adds useful signals instead of assigning arbitrary scores.
    private static void testSeveralUrlKinds() throws Exception {
        assertEquals(2, analyzeUrl("https://example.org/about").getScore(),
                "A short educational/government-style URL should remain low");
        assertEquals(5, analyzeUrl("https://www.microsoft.com/support/help").getScore(),
                "A support keyword should add meaningful but not maximum risk");
        assertTrue(analyzeUrl(
                        "https://secure-login.example.com/account/verify/password")
                        .getScore() >= 10,
                "A long URL with several credential keywords should score as risky");
        assertEquals(5, analyzeUrl("https://example.ai/login").getScore(),
                "Known TLD and login keyword points should combine predictably");
    }

    // Verifies FIFO replacement and capacity behavior in the server's private queue.
    // This is useful because the server replaces search results and only analyzes ten URLs.
    private static void testStringQueue() throws Exception {
        Class<?> queueClass = Class.forName(
                "UrlQueueServer$StringQueue");
        java.lang.reflect.Constructor<?> constructor =
                queueClass.getDeclaredConstructor(int.class);
        constructor.setAccessible(true);
        Object queue = constructor.newInstance(3);

        Method replace = queueClass.getDeclaredMethod(
                "replace", String[].class, int.class);
        replace.setAccessible(true);
        replace.invoke(queue,
                (Object) new String[] {
                        "https://one.example.com",
                        "https://two.example.com",
                        "https://three.example.com"
                },
                3);

        Method dequeue = queueClass.getDeclaredMethod("dequeue");
        dequeue.setAccessible(true);
        assertEquals("https://one.example.com", dequeue.invoke(queue),
                "The queue should remove URLs in FIFO order");
        assertEquals("https://two.example.com", dequeue.invoke(queue),
                "The queue should continue in FIFO order");
        assertEquals("https://three.example.com", dequeue.invoke(queue),
                "The final queued URL should be returned before empty");
        assertEquals(null, dequeue.invoke(queue),
                "The queue should return null when empty");
    }

    private static HeapSort.ScoredUrl analyzeUrl(String url) throws Exception {
        Method method = privateStaticMethod(
                "analyzeUrl", String.class);
        try {
            return (HeapSort.ScoredUrl) invokeMethod(method, null, url);
        } catch (AssertionError error) {
            throw error;
        }
    }

    private static Method privateStaticMethod(String name, Class<?>... parameters)
            throws Exception {
        Method method = UrlQueueServer.class.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static Object invokeMethod(Method method, Object target, Object... arguments)
            throws Exception {
        try {
            return method.invoke(target, arguments);
        } catch (InvocationTargetException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw error;
        }
    }

    private static HeapSort.ScoredUrl scored(String url, int score) {
        return new HeapSort.ScoredUrl(url, score, "test");
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        testsRun++;
        if (expected == null ? actual == null : expected.equals(actual)) {
            testsPassed++;
        } else {
            System.err.println("FAIL: " + message
                    + " (expected " + expected + ", got " + actual + ")");
        }
    }

    private static void assertTrue(boolean condition, String message) {
        testsRun++;
        if (condition) {
            testsPassed++;
        } else {
            System.err.println("FAIL: " + message);
        }
    }

    private static void assertFalse(boolean condition, String message) {
        assertTrue(!condition, message);
    }
}
