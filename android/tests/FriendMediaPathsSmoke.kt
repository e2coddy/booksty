import com.example.data.model.FriendMediaPaths
fun main() {
    val owner="aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"
    val source="bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"
    val receiver="cccccccc-cccc-4ccc-8ccc-cccccccccccc"
    val target="dddddddd-dddd-4ddd-8ddd-dddddddddddd"
    val path="$owner/$source/eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee.jpg"
    check(FriendMediaPaths.sourceBelongsTo(path,owner,source))
    check(!FriendMediaPaths.sourceBelongsTo(path,receiver,source))
    check(!FriendMediaPaths.sourceBelongsTo(path,owner,target))
    check(!FriendMediaPaths.sourceBelongsTo("$owner/$source/../a.jpg",owner,source))
    val dest=FriendMediaPaths.copyDestination(receiver,target,path)
    check(dest.startsWith("$receiver/$target/"))
    check(dest.endsWith(".jpg"))
    check(dest==FriendMediaPaths.copyDestination(receiver,target,path))
    check(dest!=FriendMediaPaths.copyDestination(receiver,source,path))
    println("Friend media path and destination tests passed")
}
