# Synthetic TLS fixture only

The DER files were generated locally solely for isolated unit tests. The server key is intentionally a public test fixture, has no account or production authority, and must never be used in a deployed server. The CA is only injected from cfg(test); production uses webpki public roots and refuses loopback/private addresses. No real credential was read or copied.
