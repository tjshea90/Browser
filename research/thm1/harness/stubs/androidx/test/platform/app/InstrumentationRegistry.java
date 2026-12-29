package androidx.test.platform.app;
public final class InstrumentationRegistry { static android.app.Instrumentation i; static android.os.Bundle a;
 public static void registerInstance(android.app.Instrumentation x, android.os.Bundle y){ i=x; a=y; } public static android.app.Instrumentation getInstrumentation(){ return i; } public static android.os.Bundle getArguments(){ return a; } }