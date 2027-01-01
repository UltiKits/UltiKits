# Review precedents

- #110 — If inventory space changes after the capacity check, the service drops leftovers for the recipient and sends a chat warning. The success dialog can obscure that warning until dismissed. The claim result does not distinguish partial inventory delivery. Revisit when changing the delivery result contract.
- #123 — New kits appear last until reload or restart. For duplicate definitions, the first valid filename sets the list position and the last valid file supplies the contents. Revisit immediate sorting if the catalogue starts tracking the first filename separately.
