package com.dunerealms.menus;
final class RiaReference {
 private RiaReference(){}
 static String normalize(String text){if(text==null)return null;String value=text.strip().toUpperCase(java.util.Locale.ROOT);return value.matches("RIA-[A-F0-9]{32}")?value:null;}
}
