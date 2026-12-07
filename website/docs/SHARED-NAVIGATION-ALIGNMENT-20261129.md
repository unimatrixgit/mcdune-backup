# Shared menu alignment — 29 November 2026

Owner clarified the issue concerns the navigation menu, not the centered masthead artwork. The inherited homepage .wrap width:min(1240px,calc(100% - 64px)) centered the navigation container on wider displays. Keep the masthead unchanged and remove the content-column width cap from the shared navigation row.

The one shared stylesheet now gives .nav-inner a full-width row with 32px desktop, 20px intermediate and 14px mobile gutters. This applies through the existing generated shared header on Staff, portal and CP/native consumers; no Staff-only header or parallel layout was added.

Validation: website asset build passed; 12 shared-chrome tests passed. Browser verification used the exact generated public assets locally: at viewport1920, before menuLeft332.5/accountRight1572.5, after menuLeft32/accountRight1873; logo center952.5 unchanged. At mobile390, document width390, menu toggle visible and within viewport. Local preview does not include live staff-register API data. Canonical CI/publication and live CSS verification remain required.
