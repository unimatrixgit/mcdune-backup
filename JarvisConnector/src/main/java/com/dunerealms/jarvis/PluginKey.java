package com.dunerealms.jarvis;

import java.util.*;
import java.util.regex.Pattern;

/** Internal CI-owned command mapping. It is never authority to execute a domain key. */
public record PluginKey(String action,String plugin,String version,String command,
                        Map<String,Field> fields,List<List<String>> steps) {
 public enum Field { UUID, NAME, NON_NEGATIVE_NUMBER }
 private static final Pattern PLACEHOLDER=Pattern.compile("\\{([a-z][A-Za-z0-9]{0,39})}");
 public PluginKey {
  if(action==null||!action.matches("[a-z][a-z0-9.-]{0,63}")||plugin==null||plugin.isBlank()||version==null||version.isBlank()||command==null||!command.matches("[a-z][a-z0-9_-]*:[a-z][a-z0-9_-]*"))throw new IllegalArgumentException("Invalid plugin mapping");
  fields=Map.copyOf(fields);steps=steps.stream().map(List::copyOf).toList();
  if(steps.isEmpty()||steps.size()>64)throw new IllegalArgumentException("Command steps required");
  for(var step:steps){if(step.isEmpty()||step.size()>32)throw new IllegalArgumentException("Invalid command step");for(String token:step){var m=PLACEHOLDER.matcher(token);if(m.matches()){if(!fields.containsKey(m.group(1)))throw new IllegalArgumentException("Unknown mapped field");}else if(!token.matches("[A-Za-z0-9_.:/=+,-]{1,256}"))throw new IllegalArgumentException("Invalid command token");}}
 }
 public List<List<String>> arguments(Map<String,String> values){
  if(!values.keySet().equals(fields.keySet()))throw new IllegalArgumentException("Mapped fields do not match");
  for(var field:fields.entrySet()){
   String value=values.get(field.getKey());if(value==null)throw new IllegalArgumentException("Missing mapped field");
   boolean valid=switch(field.getValue()){
    case UUID->value.matches("[a-fA-F0-9]{8}(?:-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}");
    case NAME->value.matches("[A-Za-z0-9_.-]{1,32}");
    case NON_NEGATIVE_NUMBER->{try{double n=Double.parseDouble(value);yield Double.isFinite(n)&&n>=0&&n<=1000000&&value.matches("[0-9]+(?:\\.[0-9]+)?");}catch(NumberFormatException e){yield false;}}
   };if(!valid)throw new IllegalArgumentException("Invalid mapped "+field.getKey());
  }
  return steps.stream().map(step->step.stream().map(token->{var m=PLACEHOLDER.matcher(token);return m.matches()?values.get(m.group(1)):token;}).toList()).toList();
 }
}
