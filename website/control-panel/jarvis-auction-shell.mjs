import {jarvisApplicationDocument} from './jarvis-application-shell.mjs';
export const jarvisAuctionDocument=source=>jarvisApplicationDocument(source).replace('DuneRealms · Recruitment Application','DuneRealms · Starport Auction').replace('/v2/cp-v2-jarvis-application.mjs','/v2/cp-v2-jarvis-auction.mjs');
