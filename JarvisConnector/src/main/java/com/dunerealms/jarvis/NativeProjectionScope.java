package com.dunerealms.jarvis;
import java.util.Set;
import java.util.stream.Collectors;
final class NativeProjectionScope {
 static Set<String> retired(Set<String> owned,Set<String> present,Set<String> review){
  return owned.stream().filter(id->!present.contains(id)&&!review.contains(id)).collect(Collectors.toUnmodifiableSet());
 }
}
