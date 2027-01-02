"""Private statement renderer. JSON in, PDF out; no network or customer files."""
import sys,json,io,os
from datetime import datetime
from zoneinfo import ZoneInfo
from xml.sax.saxutils import escape
from reportlab.platypus import SimpleDocTemplate,Paragraph,Spacer,Table,TableStyle,KeepTogether
from reportlab.lib import colors
from reportlab.lib.styles import getSampleStyleSheet,ParagraphStyle
from reportlab.lib.enums import TA_RIGHT
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
import reportlab

def render(data,logo):
    output=io.BytesIO()
    fonts=os.path.join(os.path.dirname(reportlab.__file__),'fonts')
    regular=os.path.join(fonts,'Vera.ttf');bold=os.path.join(fonts,'VeraBd.ttf')
    if not os.path.isfile(regular):
        regular='/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf';bold='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
    pdfmetrics.registerFont(TTFont('Bank',regular))
    pdfmetrics.registerFont(TTFont('BankBold',bold))
    pdfmetrics.registerFontFamily('Bank',normal='Bank',bold='BankBold',italic='Bank',boldItalic='BankBold')
    green=colors.HexColor('#15392f');gold=colors.HexColor('#ad8c3e');ink=colors.HexColor('#213b33')
    styles=getSampleStyleSheet()
    styles.add(ParagraphStyle(name='BankBody',fontName='Bank',fontSize=8.4,leading=12,textColor=ink,spaceAfter=3))
    styles.add(ParagraphStyle(name='BankSmall',parent=styles['BankBody'],fontSize=7.1,leading=10))
    styles.add(ParagraphStyle(name='BankRight',parent=styles['BankBody'],alignment=TA_RIGHT))
    styles.add(ParagraphStyle(name='BankTitle',fontName='BankBold',fontSize=23,leading=28,textColor=green,spaceAfter=12))
    p=lambda text,style='BankBody':Paragraph(escape(str(text)),styles[style])
    number=lambda s:' '.join(s[i:i+4] for i in range(0,len(s),4))
    month=datetime.strptime(data['month'],'%Y-%m').strftime('%B %Y')
    doc=SimpleDocTemplate(output,pagesize=A4,rightMargin=40,leftMargin=40,topMargin=96,bottomMargin=58,title='Imperial Postbank - '+month,author='Imperial Postbank')
    def page(canvas,document):
        w,h=A4
        canvas.setFillColor(green);canvas.rect(0,h-77,w,77,fill=1,stroke=0)
        if logo and os.path.isfile(logo):canvas.drawImage(logo,40,h-66,width=150,height=46,preserveAspectRatio=True,anchor='c',mask='auto')
        else:
            canvas.setFillColor(colors.white);canvas.setFont('BankBold',17);canvas.drawString(40,h-43,'Imperial Postbank')
        canvas.setFillColor(colors.HexColor('#ead8a3'));canvas.setFont('Bank',9);canvas.drawRightString(w-40,h-34,'ACCOUNT STATEMENT');canvas.drawRightString(w-40,h-51,month)
        canvas.setStrokeColor(gold);canvas.line(40,46,w-40,46)
        canvas.setFillColor(ink);canvas.setFont('Bank',7);canvas.drawString(40,33,'DuneRealms | Game-currency banking | Amounts in Dunemarks (DM)');canvas.drawRightString(w-40,33,'Page '+str(document.page))
    story=[p('Account statement','BankTitle')]
    if data['provisional']:story += [p('PROVISIONAL - Current month. New postings may still change this statement.','BankSmall'),Spacer(1,9)]
    metadata=Table([[p('ACCOUNT HOLDER'),p(data['account']['holder'])],[p('ACCOUNT'),p(data['account']['name'])],[p('ACCOUNT NUMBER'),p(number(data['account']['number']))],[p('STATEMENT PERIOD'),p(month)]],colWidths=[140,375])
    metadata.setStyle(TableStyle([('VALIGN',(0,0),(-1,-1),'TOP'),('BACKGROUND',(0,0),(0,-1),colors.HexColor('#eff3ef')),('BOX',(0,0),(-1,-1),0.5,colors.HexColor('#cbd6ce')),('LEFTPADDING',(0,0),(-1,-1),10),('TOPPADDING',(0,0),(-1,-1),7),('BOTTOMPADDING',(0,0),(-1,-1),7)]))
    story += [metadata,Spacer(1,18)]
    summary=Table([[p('Opening balance'),p(data['opening']+' DM','BankRight')],[p('Closing balance'),p(data['closing']+' DM','BankRight')]],colWidths=[340,175]);summary.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,-1),colors.HexColor('#f6f2e7')),('LINEABOVE',(0,0),(-1,0),1,gold),('LEFTPADDING',(0,0),(-1,-1),10),('TOPPADDING',(0,0),(-1,-1),8),('BOTTOMPADDING',(0,0),(-1,-1),8)]));story += [summary,Spacer(1,18)]
    rows=[[p('Posting date','BankSmall'),p('Reference / counterparty','BankSmall'),p('Amount DM','BankSmall'),p('Balance DM','BankSmall')]]
    for e in data['entries']:
        debit=e['amount'].startswith('-');other=e['to'] if debit else e['from']
        text='<b>'+escape(e['reference'])+'</b><br/>'+('To: ' if debit else 'From: ')+escape(other['name'])+'<br/>'+escape(number(other['number']))+'<br/><font size="6.1">'+escape(e['paymentId'])+'</font>'
        amount=('-' if debit else '+')+e['amount'].lstrip('-')
        rows.append([p(datetime.fromtimestamp(e['date']/1000,ZoneInfo('Europe/Brussels')).strftime('%d %b %Y\n%H:%M'),'BankSmall'),Paragraph(text,styles['BankSmall']),p(amount,'BankRight'),p(e['balance'],'BankRight')])
    if len(rows)>1:
        table=Table(rows,colWidths=[78,247,95,95],repeatRows=1,hAlign='LEFT');table.setStyle(TableStyle([('VALIGN',(0,0),(-1,-1),'TOP'),('BACKGROUND',(0,0),(-1,0),colors.HexColor('#e5ece6')),('ROWBACKGROUNDS',(0,1),(-1,-1),[colors.white,colors.HexColor('#f7f9f6')]),('LINEBELOW',(0,0),(-1,0),1,gold),('LINEBELOW',(0,1),(-1,-1),0.3,colors.HexColor('#d8dfd8')),('LEFTPADDING',(0,0),(-1,-1),8),('RIGHTPADDING',(0,0),(-1,-1),8),('TOPPADDING',(0,0),(-1,-1),9),('BOTTOMPADDING',(0,0),(-1,-1),9)]));story.append(table)
    else:story.append(p('No posted transactions during this month.'))
    generated=datetime.fromtimestamp(data['generatedAt']/1000,ZoneInfo('Europe/Brussels')).strftime('%d %B %Y %H:%M')
    story += [Spacer(1,18),p('Only posted entries are included. Pending and rejected instructions do not affect the closing balance. Posting times use Europe/Brussels.','BankSmall'),p('Generated '+generated+' | Statements are free for all account packages.','BankSmall')]
    doc.build(story,onFirstPage=page,onLaterPages=page)
    return output.getvalue()
if __name__=='__main__':
    payload=json.load(sys.stdin)
    sys.stdout.buffer.write(render(payload,sys.argv[1] if len(sys.argv)>1 else None))
