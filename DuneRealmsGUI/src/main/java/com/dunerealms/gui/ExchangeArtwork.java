package com.dunerealms.gui;
final class ExchangeArtwork {
 static String background(int screen){if(screen<0||screen>4)throw new IllegalArgumentException("Unknown Exchange screen");var out=new StringBuilder("\uE7FF");for(int row=0;row<4;row++){for(int col=0;col<4;col++)out.append((char)(0xE700+screen*16+row*4+col)).append('\uE7FE');out.append('\uE7FD');}return out.toString();}
 private ExchangeArtwork(){}
}
