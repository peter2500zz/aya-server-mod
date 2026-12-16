package plus.mygo.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import plus.mygo.tpa.TpaRequests;

/**
 * /tpa 指令。
 * <p>
 * 仅限玩家执行。向目标在线玩家<b>发起一条传送请求</b>，而非立即传送：目标可在
 * {@link TpaRequests#TIMEOUT_SECONDS} 秒内用 {@code /accept} 接受或 {@code /reject} 拒绝，
 * 逾期请求失效；发起者可用 {@code /cancel} 撤销。<b>接受后被传送的是发起者自己</b>。
 * <p>
 * 反向的 {@code /tphere}（请对方传送到自己身边）见 {@link TpHereCommand}。
 * 两者共用同一条请求记录，因此对同一玩家只能同时存在其中一条。
 * <p>
 * 参数使用 {@link EntityArgument#player()}，提供与原版 /tell 完全一致的玩家补全体验
 * （在线玩家名 + @s/@p 等选择器，但因 player() 限制，选择器最终必须解析为恰好一名玩家）。
 * <p>
 * 请求的状态管理、计时与全部相关消息由 {@link TpaRequests} 负责，本类只做参数解析与转发。
 */
public class TpaCommand {

    /** 指令参数名，用于从 CommandContext 中按名称读取参数值。 */
    private static final String ARG_PLAYER = "player";

    /**
     * 向 Fabric 命令系统注册 /tpa 指令。
     * 应在 {@link plus.mygo.AyaServerMod#onInitialize()} 中调用一次，且仅调用一次。
     */
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("tpa")
                // 声明任何来源都可执行，非玩家由 execute 中的 getPlayerOrException() 拦下。
                // 不可改用 requires(isPlayer)：那会让本指令被标记为受限指令，
                // 玩家点击聊天里的按钮时会弹出提权确认框（详见 CLAUDE.md「命令编写规范」）。
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_ALL))
                .then(Commands.argument(ARG_PLAYER, EntityArgument.player())
                    // EntityArgument.player() 内置与原版 /tell 完全相同的补全逻辑：
                    //   - Tab 补全自动列出在线玩家名，并支持 @s/@p 等选择器
                    //   - 目标玩家不在线时，由原版错误系统（EntityArgument.NO_PLAYERS_FOUND）
                    //     返回已本地化的提示，无需自定义错误消息
                    .executes(TpaCommand::execute)
                )
            )
        );
    }

    /**
     * 指令执行逻辑：向目标玩家发起传送请求。
     *
     * @param context Brigadier 提供的指令上下文
     * @return 1 表示请求已发出；0 表示被并发约束或自我请求拒绝（原因由 TpaRequests 告知发起者）
     * @throws CommandSyntaxException 目标玩家不在线或选择器匹配到多名玩家时，
     *                                由 {@link EntityArgument} 内部抛出（含原版本地化错误提示）
     */
    private static int execute(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        // 来源不是玩家时在此抛出原版本地化错误（permissions.requires.player）
        ServerPlayer requester = context.getSource().getPlayerOrException();

        // EntityArgument.getPlayer() 在目标不在线时抛出 CommandSyntaxException，
        // 原版已提供本地化错误消息，无需自行处理 null 情况
        ServerPlayer target = EntityArgument.getPlayer(context, ARG_PLAYER);

        // REQUESTER_TO_TARGET：接受后是发起者自己被传送过去
        return TpaRequests.create(requester, target, TpaRequests.Movement.REQUESTER_TO_TARGET);
    }
}
