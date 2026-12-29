"""Run: python -m unittest discover -s model/v6 -p 'test_packed.py'"""
import unittest
import torch
from export import pack_sparse
from train_qat import quantize


class PackedTest(unittest.TestCase):
    def test_all_zero_matrix_roundtrip(self):
        w = torch.zeros(4, 32)
        scale, raw, codes = pack_sparse(w)
        self.assertEqual(scale, 0.0)
        import numpy as np
        residual = torch.from_numpy(np.frombuffer(raw, dtype="<f4").copy())
        decoded = torch.zeros(w.numel())
        for block, code in enumerate(codes):
            pos = block * 64 + (code & 63)
            if pos < decoded.numel():
                decoded[pos] = scale if code & 64 else -scale
        decoded = decoded.reshape(w.shape) + residual[:, None]
        torch.testing.assert_close(decoded, w)
    def test_roundtrip(self):
        for shape in [(3, 17), (8, 64), (7, 91), (2, 1)]:
            w = torch.randn(*shape)
            scale, raw, codes = pack_sparse(w)
            import numpy as np
            residual = torch.from_numpy(np.frombuffer(raw, dtype="<f4").copy())
            decoded = torch.zeros(w.numel())
            for block, code in enumerate(codes):
                pos = block * 64 + (code & 63)
                if pos < decoded.numel():
                    decoded[pos] = scale if code & 64 else -scale
            decoded = decoded.reshape(shape) + residual[:, None]
            torch.testing.assert_close(decoded, quantize(w), atol=1e-6, rtol=1e-5)
            x = torch.randn(shape[1])
            torch.testing.assert_close(decoded @ x, quantize(w) @ x, atol=1e-5, rtol=1e-5)


if __name__ == "__main__":
    unittest.main()
