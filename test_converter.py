import base64
import unittest

from converter import extract_links, to_base64, to_plain, from_base64, summarize


class ConverterTest(unittest.TestCase):

    SAMPLE = (
        "vless://11111111-2222-3333-4444-555555555555@example1.com:443"
        "?encryption=none&type=ws&security=tls&sni=example2.com#GB-London-01\n"
        "ss://MjAyMi1ibGFrZTMtY2hhY2hhMjAtcG9seTEzMDU6RmFrZUtleUZvclRlc3RzT25seT09@203.0.113.11:443#DE-Frankfurt\n"
        "vless://11111111-2222-3333-4444-555555555555@example1.com:443"
        "?encryption=none&type=ws&security=tls&sni=example2.com#GB-London-01\n"
        "какой-то мусор без ссылок; vmess://eyJ2IjoiMiJ9@example3.com:443#VM-01"
    )

    def test_extract_finds_supported_and_dedupes(self):
        links = extract_links(self.SAMPLE)
        self.assertEqual(len(links), 3)
        self.assertTrue(links[0].startswith("vless://"))
        self.assertTrue(links[1].startswith("ss://"))
        self.assertTrue(links[2].startswith("vmess://"))

    def test_extract_handles_semicolons_and_quotes(self):
        links = extract_links('vless://a@b:1#One; "ss://YWVz@203.0.113.9:443#Two", vless://c@d:2#Three')
        self.assertEqual(len(links), 3)

    def test_plain_and_base64_roundtrip(self):
        links = extract_links(self.SAMPLE)
        plain = to_plain(links)
        self.assertEqual(plain.splitlines()[0], links[0])
        decoded = from_base64(to_base64(links))
        self.assertEqual(decoded, links)

    def test_from_base64_accepts_wrapped_text(self):
        links = extract_links(self.SAMPLE)
        wrapped = "\n".join(to_base64(links)[i:i + 60] for i in range(0, len(to_base64(links)), 60))
        self.assertEqual(from_base64(wrapped), links)

    def test_summarize_counts_protocols(self):
        summary = summarize(extract_links(self.SAMPLE))
        self.assertIn("Конфигураций: 3", summary)
        self.assertIn("vless: 1", summary)
        self.assertIn("GB-London-01", summary)

    def test_base64_subscription_decodes_by_clients_standard(self):
        links = extract_links(self.SAMPLE)
        decoded = base64.b64decode(to_base64(links)).decode("utf-8")
        self.assertEqual(decoded, to_plain(links))


if __name__ == "__main__":
    unittest.main()
