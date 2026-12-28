# Patched ice4j classes

These replace the classes of the same name in ice4j 3.2-34-g03a50eb (Apache License 2.0). The changes are marked with `TAF:`.

- `StunDatagramPacketFilter.equals()` ignored the server. With relays on several TURN servers, all but one of them
  connected but received no data.
- Packets over 1500 bytes were cut off. As TURN ChannelData that starts at 1496 bytes of payload.
- `MergingDatagramSocket` switched to a socket when it received a packet there that it then discarded. Sending failed
  with an `IllegalArgumentException` until the next accepted packet.

When updating ice4j, delete the classes if the new version has the fixes, or else copy and patch them again.
