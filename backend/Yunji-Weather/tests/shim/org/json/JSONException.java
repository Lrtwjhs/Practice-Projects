package org.json;

/** JVM 测试替身，行为与 org.json 一致。 */
public class JSONException extends Exception {
    public JSONException() {
        super();
    }

    public JSONException(String message) {
        super(message);
    }

    public JSONException(String message, Throwable cause) {
        super(message, cause);
    }
}
