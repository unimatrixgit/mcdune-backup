// Shared public-page finish. Native workspaces keep their approved local accents.
export const HOUSE_STYLE_CSS=`
/* DuneRealms public house style */
body.dune-public-page{--dune-bg:#0b241c;--dune-panel:#17392d;--dune-gold:#d2b66d;--dune-paper:#eee6ce;background-color:var(--dune-bg);color:var(--dune-paper)}
.dune-public-page main h1,.dune-public-page main h2,.dune-public-page main h3{font-family:Georgia,serif;color:#ead39b;line-height:1.25;overflow-wrap:anywhere}
.dune-public-page main h1 em,.dune-public-page main h2 em{color:#e3c678}
.dune-public-page main :is(.page-intro,.hero){border:1px solid #a58d50;border-radius:14px;background:linear-gradient(105deg,#1c3e30f2,#102d26e8),url('https://www.dunerealms.com/assets/sietch.webp') center/cover;padding:clamp(22px,3vw,42px);margin-bottom:28px}
.dune-public-page main :is(.panel,.response,.guide,.private,.stats>div){border-color:#7a8050;background-color:#143328;color:#e5e4cd}
.dune-public-page main :is(input,select,textarea){max-width:100%;box-sizing:border-box}
.dune-public-page main :is(pre,code){overflow-wrap:anywhere}.dune-public-page main pre{max-width:100%;overflow-x:auto}
.dune-public-page main :focus-visible{outline:3px solid #f0d392;outline-offset:3px}
.dune-public-page .account-example{max-width:1320px;margin:36px auto;padding:0 clamp(16px,3vw,36px)}
@media(max-width:650px){.dune-public-page main :is(.page-intro,.hero){border-radius:10px}.dune-public-page main h1{font-size:clamp(26px,8vw,42px)}}
`;
