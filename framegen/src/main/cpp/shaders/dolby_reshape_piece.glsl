#ifdef __cplusplus
inline
#endif
int selectDolbyReshapePiece(const float pivots[9], int pieceCount, float signal) {
    int count = pieceCount < 1 ? 1 : (pieceCount > 8 ? 8 : pieceCount);
    int piece = 0;
    // Internal pivot i starts piece i. The final endpoint has no following piece.
    for (int index = 1; index < count; ++index) {
        if (signal >= pivots[index]) piece = index;
    }
    return piece;
}
