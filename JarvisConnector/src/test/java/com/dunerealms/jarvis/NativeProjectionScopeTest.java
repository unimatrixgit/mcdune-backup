package com.dunerealms.jarvis;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Set;
import org.junit.jupiter.api.Test;
class NativeProjectionScopeTest {
 @Test void onlyOwnedAbsentAndResolvedProjectionsCanBeRetired(){
  assertEquals(Set.of("remote-war"),NativeProjectionScope.retired(Set.of("local","remote-war","needs-review"),Set.of("local","unmanaged"),Set.of("needs-review")));
  assertEquals(Set.of(),NativeProjectionScope.retired(Set.of("local"),Set.of("local"),Set.of()));
  assertEquals(Set.of(),NativeProjectionScope.retired(Set.of(),Set.of("unmanaged"),Set.of()));
 }
}
