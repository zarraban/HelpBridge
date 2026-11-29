import socketserver


class SmtpHandler(socketserver.StreamRequestHandler):
    recipients = {"direct@example.test", "retry@example.test"}

    def reply(self, message):
        self.wfile.write(message.encode("ascii") + b"\r\n")

    def handle(self):
        self.request.settimeout(5)
        try:
            self.serve_session()
        except (ConnectionError, TimeoutError):
            return

    def serve_session(self):
        self.reply("220 HelpBridge demo SMTP")
        recipient = None
        for line in self.rfile:
            command = line.decode("ascii", errors="replace").strip()
            upper = command.upper()
            if upper.startswith(("EHLO ", "HELO ", "NOOP")):
                self.reply("250 demo")
            elif upper.startswith(("MAIL FROM:", "RSET")):
                recipient = None
                self.reply("250 OK")
            elif upper.startswith("RCPT TO:"):
                address = command.split(":", 1)[1].strip().strip("<>").lower()
                if address not in self.recipients:
                    self.reply("550 Unknown demo recipient")
                elif address == "retry@example.test" and not self.server.retry_rejected:
                    self.server.retry_rejected = True
                    print(f"smtp=temporary-rejection recipient={address}", flush=True)
                    self.reply("450 Mailbox temporarily unavailable")
                else:
                    recipient = address
                    self.reply("250 OK")
            elif upper == "DATA" and recipient:
                self.reply("354 End data with <CRLF>.<CRLF>")
                for data in self.rfile:
                    if data == b".\r\n":
                        print(f"smtp=accepted recipient={recipient}", flush=True)
                        self.reply("250 Accepted")
                        recipient = None
                        break
            elif upper == "QUIT":
                self.reply("221 Bye")
                return
            else:
                self.reply("503 Bad command sequence")


if __name__ == "__main__":
    with socketserver.TCPServer(("0.0.0.0", 1025), SmtpHandler) as server:
        server.retry_rejected = False
        server.serve_forever()
