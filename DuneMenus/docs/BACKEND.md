# Existing JARVIS backend

JarvisBackend invokes JarvisTranslator public methods. Mutations retain quoted listing identity/version/price, membership identity and authority revision, Guild key/version/fare, equipment quote IDs, cash denominations and request references. The central backend remains authoritative. JarvisConnector source is unchanged by this presentation integration.

Native NPC services retain their existing callbacks through DunerealmsGUI's SuppliedMenus bridge. The bridge preserves the original GuiSession claim and uses the new frontend only for presentation. A renderer session must not create another GuiSession that replaces that native claim.

No demo backend is packaged. An unavailable backend fails closed; no locally invented balances, missions or permissions are substituted.
