package com.dunerealms.gui;
/** Four by four bounded bitmap glyphs, each <=256px, compose one crisp screen. */
final class GuiArtwork {
 static String background(int oldGlyph){
  int index=oldGlyph>=0xE340?oldGlyph-0xE340+16:oldGlyph>=0xE330?oldGlyph-0xE330+11:oldGlyph>=0xE310?oldGlyph-0xE310+6:oldGlyph-0xE300;
  if(index<0||index>19)throw new IllegalArgumentException("Unknown GUI screen");
  StringBuilder result=new StringBuilder("\uE32F");
  for(int row=0;row<4;row++){for(int column=0;column<4;column++)result.append((char)(0xE400+index*16+row*4+column)).append('\uE32E');result.append('\uE32D');}
  return result.toString();
 }
}
