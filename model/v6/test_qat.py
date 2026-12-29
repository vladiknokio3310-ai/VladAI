"""CPU smoke tests for the VLM6 training approximation."""
import unittest
import torch
from train_qat import quantize, SparseLinear, QATBlock


class TestSparse(unittest.TestCase):
    def test_row_mean(self):
        w = torch.randn(7, 19)
        q = quantize(w)
        self.assertEqual(q.shape, w.shape)
        torch.testing.assert_close(q.mean(1), w.mean(1), atol=1e-6, rtol=1e-5)

    def test_gradients(self):
        layer = SparseLinear(19, 7)
        x = torch.randn(3, 19, requires_grad=True)
        layer(x).square().mean().backward()
        self.assertTrue(torch.isfinite(layer.weight.grad).all())
        self.assertGreater(layer.weight.grad.abs().sum().item(), 0)
        self.assertIsNotNone(x.grad)

    def test_block(self):
        block = QATBlock(16, 4, 0)
        x = torch.randn(2, 8, 16, requires_grad=True)
        y = block(x)
        self.assertEqual(y.shape, x.shape)
        y.sum().backward()
        self.assertIsNotNone(block.qkv.weight.grad)


if __name__ == "__main__":
    unittest.main()
