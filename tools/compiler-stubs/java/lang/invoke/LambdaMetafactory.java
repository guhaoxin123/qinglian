package java.lang.invoke;
/** javac-only bootstrap descriptor missing from the Android SDK; NEVER package in APK/D8. */
public final class LambdaMetafactory {
 public static CallSite metafactory(MethodHandles.Lookup caller,String name,MethodType type,MethodType sam,MethodHandle implementation,MethodType instantiated)throws LambdaConversionException {throw new AssertionError("compile-only");}
 public static CallSite altMetafactory(MethodHandles.Lookup caller,String name,MethodType type,Object... args)throws LambdaConversionException {throw new AssertionError("compile-only");}
}
